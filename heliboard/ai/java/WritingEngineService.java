// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.app.Service;
import java.util.concurrent.atomic.AtomicLong;
import android.content.Intent;
import android.os.*;
import java.util.concurrent.*;
/** The UI stays in the IME; routing and inference stay in a private worker process. */
public final class WritingEngineService extends Service {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean busy,cancelled;
    private volatile GroqClient online;
    private volatile OpenRouterClient router;
    private volatile NvidiaClient nvidia;
    private volatile ZaiClient zai;
    private volatile GeminiClient gemini;
    private volatile OfflineEngine offline;
    private final Messenger messenger=new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message message) {
            if(message.what==2) {
                stopGeneration();
                return;
            }
            if(message.what!=1)return;
            Bundle data=message.getData();
            data.setClassLoader(WritingEngineService.class.getClassLoader());
            ResultReceiver receiver=data.getParcelable("receiver");
            if(receiver==null)return;
            if(busy) {
                send(receiver,3,"Aguarde o cancelamento anterior terminar.",null);
                return;
            }
            busy=true;
            cancelled=false;
            String prompt=data.getString("prompt","");
            // Ortografia usa o modelo gratuito mais forte de cada provedor;
            // as outras tarefas seguem nos modelos rápidos. Gemini por último.
            final boolean proof="Ortografia e gramática".equals(data.getString("task",""));
            String requestedMode=data.getString("mode",AiPreferences.OFFLINE);
            final String mode=AiPreferences.AUTO.equals(requestedMode)||AiPreferences.ONLINE.equals(requestedMode)?requestedMode:AiPreferences.OFFLINE;
            int limit=Math.max(16,Math.min(256,data.getInt("limit",256)));
            boolean benchmark=data.getBoolean("benchmark",false);
            worker.execute(()-> {
                long start=SystemClock.elapsedRealtime();
                final AtomicLong peak=new AtomicLong();
                final BatteryManager battery=(BatteryManager)getSystemService(BATTERY_SERVICE);
                final long energyBefore=benchmark&&battery!=null?battery.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER):-1;
                ScheduledExecutorService sampler=benchmark?Executors.newSingleThreadScheduledExecutor():null;
                if(sampler!=null)sampler.scheduleAtFixedRate(()-> {
                    peak.accumulateAndGet(Debug.getPss(),Math::max);
                },0,300,TimeUnit.MILLISECONDS);
                try {
                    boolean key=SecretStore.hasGeminiKey(WritingEngineService.this)||
                        SecretStore.hasOpenRouterKey(WritingEngineService.this)||
                        SecretStore.hasNvidiaKey(WritingEngineService.this)||
                        SecretStore.hasZaiKey(WritingEngineService.this)||
                        SecretStore.hasKey(WritingEngineService.this);
                    final java.util.concurrent.atomic.AtomicReference<String> geminiIssue=
                        new java.util.concurrent.atomic.AtomicReference<>("");
                    final java.util.concurrent.atomic.AtomicReference<String> routerIssue=new java.util.concurrent.atomic.AtomicReference<>("");
                    final java.util.concurrent.atomic.AtomicReference<String> groqIssue=new java.util.concurrent.atomic.AtomicReference<>("");
                    final java.util.concurrent.atomic.AtomicReference<String> nvidiaIssue=new java.util.concurrent.atomic.AtomicReference<>("");
                    final java.util.concurrent.atomic.AtomicReference<String> zaiIssue=new java.util.concurrent.atomic.AtomicReference<>("");
                    offline=new OfflineEngine(WritingEngineService.this,()->cancelled);
                    InferenceRouter.Backend remote=(p,n,partial)-> {
                        // Measured on the Nothing Phone (1): Groq is fastest;
                        // Gemini timed out or returned 503, so it is last online.
                        if(SecretStore.hasKey(WritingEngineService.this)) {
                            try {
                                String secret;
                                try {secret=SecretStore.read(WritingEngineService.this);}
                                catch(Exception e) {throw new GroqClient.Failure(401);}
                                String groqModel=proof?GroqClient.PROOF_MODEL:GroqClient.MODEL;
                                send(receiver,4,"Processando com Groq · "+groqModel+"…",null);
                                online=new GroqClient(secret,groqModel,()->cancelled);
                                return online.generate(p,n,partial);
                            }
                            catch(Exception error) {
                                InferenceRouter.check(()->cancelled);
                                groqIssue.set(error instanceof GroqClient.Failure?
                                    "HTTP "+((GroqClient.Failure)error).status:"falha de conexão");
                                if(!SecretStore.hasNvidiaKey(WritingEngineService.this)&&
                                    !SecretStore.hasZaiKey(WritingEngineService.this)&&
                                    !SecretStore.hasOpenRouterKey(WritingEngineService.this)&&
                                    !SecretStore.hasGeminiKey(WritingEngineService.this))throw error;
                                send(receiver,4,"Groq não concluiu. Tentando NVIDIA/Z.AI/OpenRouter…",null);
                            }
                            finally {online=null;}
                        }
                        if(SecretStore.hasNvidiaKey(WritingEngineService.this)) {
                            try {
                                String secret=SecretStore.readNvidia(WritingEngineService.this);
                                String nvidiaModel=proof?NvidiaClient.PROOF_MODEL:NvidiaClient.MODEL;
                                send(receiver,4,"Processando com NVIDIA · "+nvidiaModel+"…",null);
                                nvidia=new NvidiaClient(secret,nvidiaModel,()->cancelled);
                                return nvidia.generate(p,n,partial);
                            }
                            catch(Exception error) {
                                InferenceRouter.check(()->cancelled);
                                nvidiaIssue.set(NvidiaClient.diagnostic(error));
                                if(!SecretStore.hasZaiKey(WritingEngineService.this)&&
                                    !SecretStore.hasOpenRouterKey(WritingEngineService.this)&&
                                    !SecretStore.hasGeminiKey(WritingEngineService.this))throw error;
                                send(receiver,4,"NVIDIA falhou ("+nvidiaIssue.get()+"). Tentando Z.AI/reserva online…",null);
                            }
                            finally {nvidia=null;}
                        }
                        if(SecretStore.hasZaiKey(WritingEngineService.this)) {
                            try {
                                String secret=SecretStore.readZai(WritingEngineService.this);
                                send(receiver,4,"Processando com Z.AI · "+ZaiClient.MODEL+"…",null);
                                zai=new ZaiClient(secret,()->cancelled);
                                return zai.generate(p,n,partial);
                            }
                            catch(Exception error) {
                                InferenceRouter.check(()->cancelled);
                                zaiIssue.set(ZaiClient.diagnostic(error));
                                if(!SecretStore.hasOpenRouterKey(WritingEngineService.this)&&
                                    !SecretStore.hasGeminiKey(WritingEngineService.this))throw error;
                                send(receiver,4,"Z.AI falhou ("+zaiIssue.get()+"). Tentando OpenRouter/Gemini…",null);
                            }
                            finally {zai=null;}
                        }
                        if(SecretStore.hasOpenRouterKey(WritingEngineService.this)) {
                            try {
                                String model=proof?OpenRouterClient.PROOF_MODEL:
                                    AiPreferences.openRouterModel(WritingEngineService.this);
                                String secret=SecretStore.readOpenRouter(WritingEngineService.this);
                                send(receiver,4,"Processando com OpenRouter · "+model+"…",null);
                                router=new OpenRouterClient(secret,model,()->cancelled);
                                return router.generate(p,n,partial);
                            }
                            catch(Exception error) {
                                InferenceRouter.check(()->cancelled);
                                routerIssue.set(OpenRouterClient.diagnostic(error));
                                if(!SecretStore.hasGeminiKey(WritingEngineService.this))throw error;
                                send(receiver,4,"OpenRouter falhou ("+routerIssue.get()+"). Tentando Gemini por último…",null);
                            }
                            finally {router=null;}
                        }
                        if(!SecretStore.hasGeminiKey(WritingEngineService.this))
                            throw new IllegalStateException("Cadastre Groq, NVIDIA, Z.AI, OpenRouter ou Gemini.");
                        final String secret=SecretStore.readGemini(WritingEngineService.this);
                        try {
                            return GeminiCascade.run(
                                model -> {
                                    gemini=new GeminiClient(model,secret,()->cancelled);
                                    return gemini.generate(p,n,partial);
                                },
                                ()->cancelled,
                                progress->send(receiver,4,progress,null),
                                geminiIssue::set);
                        }
                        finally {gemini=null;}
                    };
                    InferenceResult result=InferenceRouter.run(mode,AiPreferences.connected(WritingEngineService.this),key,ModelStore.model(WritingEngineService.this).isFile(),prompt,limit,remote,offline,()->cancelled,s->send(receiver,4,s,null),s->send(receiver,1,s,null));
                    StringBuilder notes=new StringBuilder();
                    if(!groqIssue.get().isEmpty()&&!result.backend.startsWith("Groq"))
                        notes.append("\nGroq: ").append(groqIssue.get());
                    if(!nvidiaIssue.get().isEmpty()&&!result.backend.startsWith("NVIDIA"))
                        notes.append("\nNVIDIA: ").append(nvidiaIssue.get());
                    if(!zaiIssue.get().isEmpty()&&!result.backend.startsWith("Z.AI"))
                        notes.append("\nZ.AI: ").append(zaiIssue.get());
                    if(!routerIssue.get().isEmpty()&&!result.backend.startsWith("OpenRouter"))
                        notes.append("\nOpenRouter: ").append(routerIssue.get());
                    if(!geminiIssue.get().isEmpty()&&!result.backend.startsWith("Gemini"))
                        notes.append("\nGemini: ").append(geminiIssue.get());
                    if(notes.length()>0) result=new InferenceResult(result.text,
                        result.backend+notes.toString(),result.truncated);
                    Bundle extra=new Bundle();
                    extra.putBoolean("truncated",result.truncated);
                    extra.putString("backend",result.backend);
                    extra.putLong("duration_ms",SystemClock.elapsedRealtime()-start);
                    extra.putLong("peak_pss_kb",peak.get());
                    long energyAfter=benchmark&&battery!=null?battery.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER):-1;
                    extra.putLong("energy_nwh",energyBefore>0&&energyAfter>0&&energyBefore>=energyAfter?energyBefore-energyAfter:-1);
                    send(receiver,2,result.text,extra);
                }
                catch(Exception e) {
                    send(receiver,3,cancelled?"Cancelado.":safe(e),null);
                }
                catch(LinkageError e) {
                    send(receiver,3,"Motor offline indisponível nesta arquitetura.",null);
                }
                catch(OutOfMemoryError e) {
                    send(receiver,3,"Memória insuficiente. Experimente um modelo menor.",null);
                }
                finally {
                    if(sampler!=null)sampler.shutdownNow();
                    online=null;
                    router=null;
                    nvidia=null;
                    zai=null;
                    gemini=null;
                    offline=null;
                    busy=false;
                }
            });
        }
    });
    private static String safe(Exception e) {
        if(e instanceof GroqClient.Failure||e instanceof GeminiClient.Failure||
            e instanceof OpenRouterClient.Failure||e instanceof NvidiaClient.Failure||
            e instanceof ZaiClient.Failure||
            e instanceof IllegalStateException)return e.getMessage();
        return "Não foi possível concluir a tarefa. Confira as configurações e tente novamente.";
    }
    private static void send(ResultReceiver receiver,int code,String text,Bundle extra) {
        Bundle data=extra==null?new Bundle():extra;
        data.putString("text",text);
        receiver.send(code,data);
    }
    private void stopGeneration() {
        cancelled=true;
        GroqClient a=online;
        if(a!=null)a.cancel();
        OpenRouterClient r=router;
        if(r!=null)r.cancel();
        NvidiaClient nv=nvidia;
        if(nv!=null)nv.cancel();
        ZaiClient z=zai;
        if(z!=null)z.cancel();
        GeminiClient g=gemini;
        if(g!=null)g.cancel();
        OfflineEngine b=offline;
        if(b!=null)b.cancel();
    }
    @Override public IBinder onBind(Intent i) {
        return messenger.getBinder();
    }
    @Override public boolean onUnbind(Intent i) {
        stopGeneration();
        return false;
    }
    @Override public void onDestroy() {
        stopGeneration();
        worker.shutdownNow();
        super.onDestroy();
    }
}

