// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CancellationException;
import java.util.function.*;
import org.json.*;

/**
 * NVIDIA chat-completions transport. Runs only when an explicit writing
 * action requests online inference. No telemetry, hidden retry or redirects.
 * Never logs credentials, user prompts or raw HTTP errors.
 */
public final class NvidiaClient implements InferenceRouter.Backend {
    public static final String MODEL="nvidia/nemotron-3.5-lightning-30b-a3b";
    public static final String ULTRA="nvidia/nemotron-3-ultra-550b-a55b";
    // Ortografia: Llama 3.3 70B no endpoint gratuito da NVIDIA Build,
    // bem mais forte em português que o Nemotron leve do uso geral.
    public static final String PROOF_MODEL="meta/llama-3.3-70b-instruct";
    private static final String ENDPOINT="https://integrate.api.nvidia.com/v1/chat/completions";
    private final String endpoint,key,model;
    private final BooleanSupplier cancelled;
    private final int timeoutMs;
    private volatile HttpURLConnection connection;

    public static final class Failure extends IOException {
        public final int status;
        Failure(int code) {
            super(code==429?"Cota da NVIDIA atingida.":
                code==401||code==403?"Chave ou acesso à NVIDIA inválido.":
                code==404?"Modelo indisponível na NVIDIA.":
                "NVIDIA indisponível (HTTP "+code+").");
            status=code;
        }
    }

    public NvidiaClient(String key,BooleanSupplier cancelled) {
        this(ENDPOINT,key,MODEL,cancelled,22000);
    }
    public NvidiaClient(String key,String model,BooleanSupplier cancelled) {
        this(ENDPOINT,key,model,cancelled,40000);
    }
    /** Synthetic transport tests may use only localhost with fake keys. */
    public NvidiaClient(String endpoint,String key,String model,
                            BooleanSupplier cancelled,int timeoutMs) {
        if(!MODEL.equals(model)&&!ULTRA.equals(model)&&!PROOF_MODEL.equals(model))
            throw new IllegalArgumentException("Modelo NVIDIA não permitido.");
        if(!ENDPOINT.equals(endpoint)) {
            try {
                URL url=new URL(endpoint);
                if(!"http".equals(url.getProtocol())||!"127.0.0.1".equals(url.getHost())||
                    url.getPort()<1||url.getUserInfo()!=null||url.getRef()!=null||
                    url.getQuery()!=null)
                    throw new IllegalArgumentException("Endpoint não permitido.");
            }
            catch(MalformedURLException e) {
                throw new IllegalArgumentException("Endpoint NVIDIA inválido.");
            }
        }
        this.endpoint=endpoint;
        this.key=key;
        this.model=model;
        this.cancelled=cancelled;
        this.timeoutMs=timeoutMs;
    }
    public void cancel() {
        HttpURLConnection active=connection;
        if(active!=null)active.disconnect();
    }
    public static String diagnostic(Exception error) {
        if(error instanceof Failure) {
            int status=((Failure)error).status;
            if(status==429)return "HTTP 429 (cota gratuita)";
            if(status==401||status==403)return "HTTP "+status+" (chave ou permissão)";
            if(status==404)return "HTTP 404 (modelo sem disponibilidade)";
            return "HTTP "+status+" (serviço)";
        }
        if(error instanceof SocketTimeoutException)return "tempo limite de resposta";
        if(error instanceof UnknownHostException)return "DNS indisponível";
        if(error instanceof ConnectException)return "conexão indisponível";
        return "falha de conexão ou resposta";
    }
    @Override public InferenceResult generate(String prompt,int limit,
                                                Consumer<String> partial)throws Exception {
        InferenceRouter.check(cancelled);
        if(prompt==null||prompt.length()>12000)throw new IOException("Texto muito longo.");
        HttpURLConnection http=(HttpURLConnection)new URL(endpoint).openConnection();
        connection=http;
        try {
            http.setRequestMethod("POST");
            http.setInstanceFollowRedirects(false);
            http.setConnectTimeout(8000);
            http.setReadTimeout(timeoutMs);
            http.setDoOutput(true);
            http.setRequestProperty("Content-Type","application/json; charset=utf-8");
            http.setRequestProperty("Accept","application/json");
            http.setRequestProperty("Authorization","Bearer "+key);
            JSONObject body=new JSONObject()
                .put("model",model)
                .put("stream",false)
                .put("temperature",0.2)
                .put("max_tokens",Math.max(256,Math.min(2048,limit*6)))
                .put("messages",new JSONArray()
                    .put(new JSONObject().put("role","system").put("content",
                        "Você é um assistente de escrita em português brasileiro. "+
                        "Siga apenas a tarefa solicitada, preserve fatos, nomes, "+
                        "números, sentido e tom; retorne somente o texto final."))
                    .put(new JSONObject().put("role","user").put("content",prompt)));
            byte[] request=body.toString().getBytes(StandardCharsets.UTF_8);
            if(request.length>40000)throw new IOException("Pedido grande demais.");
            http.setFixedLengthStreamingMode(request.length);
            try(OutputStream out=http.getOutputStream()) {
                InferenceRouter.check(cancelled);
                out.write(request);
            }
            InferenceRouter.check(cancelled);
            int status=http.getResponseCode();
            if(status!=200)throw new Failure(status);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=http.getInputStream()) {
                byte[] buffer=new byte[4096];
                int n;
                while((n=in.read(buffer))!=-1) {
                    InferenceRouter.check(cancelled);
                    if(bytes.size()+n>131072)throw new IOException("Resposta muito grande.");
                    bytes.write(buffer,0,n);
                }
            }
            JSONObject result=new JSONObject(new String(
                bytes.toByteArray(),StandardCharsets.UTF_8));
            JSONArray choices=result.optJSONArray("choices");
            JSONObject first=choices==null?null:choices.optJSONObject(0);
            JSONObject message=first==null?null:first.optJSONObject("message");
            String output=message==null?"":message.optString("content","").trim();
            if(output.isEmpty()||output.length()>12000||
                output.contains("<think>")||output.contains("<|im_end|>"))
                throw new IOException("NVIDIA não retornou texto válido.");
            InferenceRouter.check(cancelled);
            String used=result.optString("model",model);
            if(used.length()>90||!used.matches("[a-zA-Z0-9._:/-]+"))used=model;
            return new InferenceResult(output,"NVIDIA · "+used,
                first!=null&&"length".equals(first.optString("finish_reason","")));
        }
        catch(IOException e) {
            if(cancelled.getAsBoolean())throw new CancellationException("Cancelado.");
            if(e instanceof Failure||e instanceof SocketTimeoutException||
                e instanceof UnknownHostException||e instanceof ConnectException)throw e;
            throw new IOException("Conexão ou resposta da NVIDIA inválida.");
        }
        finally {
            connection=null;
            http.disconnect();
        }
    }
}
