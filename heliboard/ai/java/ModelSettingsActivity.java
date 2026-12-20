// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.graphics.Color;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.*;
import java.util.concurrent.*;
/** Configuration and synthetic measurements. Real prompts never appear in this activity. */
public final class ModelSettingsActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean cancelled;
    private boolean busy,measuring,bound,offlineAttempt;
    private LinearLayout root;
    private TextView description,status,keyState,routerKeyState,nvidiaKeyState,zaiKeyState,geminiKeyState,geminiTestState,metrics;
    private Button activateOffline,add,remove,cancel,save,geminiSave,groqSave,routerSave,routerModelSave,routerTest,nvidiaSave,nvidiaTest,zaiSave,zaiTest,geminiTest,geminiProbe,geminiModelSave,measure,cancelMeasure;
    private EditText key,routerKey,nvidiaKey,zaiKey,geminiKey;
    private Spinner geminiModelSelector,routerModelSelector,offlineSelector;
    private RadioGroup modes;
    private Messenger engine;
    private int dp(int n) {
        return (int)(n*getResources().getDisplayMetrics().density+.5f);
    }
    private TextView label(String text,int size) {
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(Color.WHITE);
        v.setPadding(0,dp(10),0,dp(8));
        root.addView(v);
        return v;
    }
    private Button button(String text,String id,Runnable action) {
        Button b=new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setMinHeight(dp(48));
        if(id!=null)b.setContentDescription(id);
        b.setOnClickListener(v->action.run());
        root.addView(b,new LinearLayout.LayoutParams(-1,-2));
        return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff17191e);
        root=new LinearLayout(this);
        root.setOrientation(1);
        SettingsLayout.insets(root,dp(20));
        scroll.addView(root);
        setContentView(scroll);
        label("Assistente · configurações",24);
        label("Somente tarefas iniciadas por você enviam texto à IA. Ordem online fixa: Groq → NVIDIA → Z.AI → OpenRouter → Gemini por último. No modo Automático, o Gemma local é o último recurso. Digitação comum nunca envia texto.",14);
        modes=new RadioGroup(this);
        String[] names= {
            "Offline · somente no aparelho","Automático · Groq → NVIDIA → Z.AI → OpenRouter → Gemini → aparelho","Online · Groq → NVIDIA → Z.AI → OpenRouter → Gemini"
        };
        String[] values= {
            AiPreferences.OFFLINE,AiPreferences.AUTO,AiPreferences.ONLINE
        };
        for(int i=0;i<3;i++) {
            RadioButton radio=new RadioButton(this);
            radio.setId(android.view.View.generateViewId());
            radio.setText(names[i]);
            radio.setTextColor(Color.WHITE);
            radio.setTag(values[i]);
            radio.setContentDescription("ai_setting_"+values[i]);
            radio.setMinHeight(dp(48));
            modes.addView(radio);
            if(values[i].equals(AiPreferences.mode(this)))radio.setChecked(true);
        }
        root.addView(modes);
        save=button("Salvar modo de IA","ai_save_settings",this::saveMode);
        label("Gemini 3.8 → 3.6 · último recurso online",20);
        label("Você já pode usar sua própria chave do Google AI Studio. Não cole aqui no GitHub ou no chat. A chave é cifrada no aparelho e não entra no APK. Os textos enviados usam a política da sua conta Google; contas pagas podem ter custos.",14);
        geminiKeyState=label(SecretStore.hasGeminiKey(this)?"Chave Gemini protegida já cadastrada.":"Nenhuma chave Gemini cadastrada.",14);
        geminiKeyState.setContentDescription("ai_gemini_key_state");
        geminiKey=new EditText(this);
        geminiKey.setSingleLine(true);
        geminiKey.setTextColor(Color.WHITE);
        geminiKey.setHintTextColor(Color.LTGRAY);
        geminiKey.setHint("Cole a chave do Gemini aqui");
        geminiKey.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        geminiKey.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        geminiKey.setContentDescription("ai_gemini_key");
        root.addView(geminiKey);
        geminiSave=button("Salvar chave Gemini","ai_save_gemini_key",this::saveGeminiKey);
        label("Modelo para teste individual (não altera a ordem automática)",16);
        geminiModelSelector=new Spinner(this);
        geminiModelSelector.setContentDescription("ai_gemini_model");
        String[] geminiChoices={
            "Gemini 3.8 Flash · mais avançado",
            "Gemini 3.6 Flash · alternativa"
        };
        ArrayAdapter<String> geminiAdapter=new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item,geminiChoices);
        geminiAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        geminiModelSelector.setAdapter(geminiAdapter);
        geminiModelSelector.setSelection(GeminiClient.BACKUP_MODEL.equals(
            AiPreferences.geminiModel(this))?1:0);
        root.addView(geminiModelSelector,new LinearLayout.LayoutParams(-1,dp(48)));
        geminiModelSave=button("Lembrar modelo do teste (opcional)","ai_save_gemini_model",this::saveGeminiModel);
        geminiTest=button("Testar conexão Gemini","ai_test_gemini",this::testGemini);
        geminiProbe=button("Diagnóstico rápido do Gemini 3.8","ai_probe_gemini_38",this::probeGemini38);
        geminiTestState=label("Testes independentes e fictícios, sem mensagens pessoais ou Groq. O diagnóstico rápido envia somente 'Responda apenas OK'.",14);
        geminiTestState.setContentDescription("ai_gemini_test_state");
        geminiModelSelector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View view,
                                                 int position,long id) {
                if(geminiTestState!=null&&!isDestroyed()) {
                    String model=position==1?GeminiClient.BACKUP_MODEL:GeminiClient.MODEL;
                    geminiTestState.setText("Selecionado: "+model+
                        ". Este modelo ainda não foi testado. Toque em Testar conexão Gemini.");
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        button("Abrir minhas chaves Gemini",null,()->open("https://aistudio.google.com/api-keys"));
        button("Remover só a chave Gemini","ai_remove_gemini_key",()-> {
            stopMeasurement();
            SecretStore.removeGemini(this);
            geminiKey.setText("");
            geminiKeyState.setText("Chave Gemini removida.");
            ensureUsableMode();
            status.setText("Chave Gemini removida. As outras chaves e o modelo offline foram mantidos.");
        });

        label("OpenRouter · reserva online",20);
        label("Gratuito com limites de uso. No roteamento openrouter/free, o texto pode ser processado por provedores diferentes. Selecione Nemotron ou Qwen3 32B quando disponível. O envio só ocorre quando você aciona a IA.",14);
        routerKeyState=label(SecretStore.hasOpenRouterKey(this)?
            "Chave OpenRouter protegida já cadastrada.":
            "Nenhuma chave OpenRouter cadastrada.",14);
        routerKeyState.setContentDescription("ai_openrouter_key_state");
        routerKey=new EditText(this);
        routerKey.setSingleLine(true);
        routerKey.setTextColor(Color.WHITE);
        routerKey.setHintTextColor(Color.LTGRAY);
        routerKey.setHint("Cole sua chave do OpenRouter");
        routerKey.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        routerKey.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        routerKey.setContentDescription("ai_openrouter_key");
        root.addView(routerKey);
        routerSave=button("Salvar chave OpenRouter","ai_save_openrouter_key",this::saveOpenRouterKey);
        label("Modelo OpenRouter para revisão e teste",16);
        routerModelSelector=new Spinner(this);
        String[] routerChoices={"Roteamento gratuito (openrouter/free)",
            "Qwen3 32B gratuito (se disponível)",
            "Nemotron 3 Ultra gratuito (se disponível)"};
        ArrayAdapter<String> routerAdapter=new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item,routerChoices);
        routerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        routerModelSelector.setAdapter(routerAdapter);
        routerModelSelector.setSelection(OpenRouterClient.QWEN.equals(
            AiPreferences.openRouterModel(this))?1:
            OpenRouterClient.NEMOTRON.equals(AiPreferences.openRouterModel(this))?2:0);
        root.addView(routerModelSelector,new LinearLayout.LayoutParams(-1,dp(48)));
        routerModelSave=button("Salvar modelo OpenRouter","ai_save_openrouter_model",
            this::saveOpenRouterModel);
        routerTest=button("Testar conexão OpenRouter","ai_test_openrouter",this::testOpenRouter);
        button("Criar minha chave OpenRouter",null,
            ()->open("https://openrouter.ai/settings/keys"));
        button("Remover só a chave OpenRouter","ai_remove_openrouter_key",()-> {
            stopMeasurement();
            SecretStore.removeOpenRouter(this);
            routerKey.setText("");
            routerKeyState.setText("Chave OpenRouter removida.");
            ensureUsableMode();
            status.setText("OpenRouter removido. Chave Gemini, Groq e GGUF preservados.");
        });
        label("Groq · primeira IA online",20);
        label("Groq é tentada primeiro: foi a mais rápida nas medições no Nothing Phone (1). Na ortografia ela usa o gpt-oss-120b gratuito, o mais forte do plano grátis. Se ela falhar, entram NVIDIA, Z.AI e OpenRouter e, por último, Gemini. Serviços online podem ter cotas e custos.",14);
        keyState=label(SecretStore.hasKey(this)?"Chave Groq protegida já cadastrada.":"Nenhuma chave Groq cadastrada.",14);
        keyState.setContentDescription("ai_key_state");
        key=new EditText(this);
        key.setSingleLine(true);
        key.setTextColor(Color.WHITE);
        key.setHintTextColor(Color.LTGRAY);
        key.setHint("Cole a chave da Groq (opcional)");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        key.setContentDescription("ai_groq_key");
        root.addView(key);
        groqSave=button("Salvar chave Groq","ai_save_groq_key",this::saveGroqKey);
        button("Abrir minhas chaves Groq",null,()->open("https://console.groq.com/keys"));
        button("Remover só a chave Groq","ai_remove_key",()-> {
            stopMeasurement();
            SecretStore.remove(this);
            key.setText("");
            keyState.setText("Chave Groq removida.");
            ensureUsableMode();
            status.setText("Chave Groq removida. As outras chaves e o modelo offline foram mantidos.");
        });
        label("NVIDIA · reserva online",20);
        label("Uso geral no Nemotron rápido; na ortografia, Llama 3.3 70B gratuito para correção em português. Crie a chave em build.nvidia.com; ela fica cifrada no aparelho. O envio só ocorre quando você aciona a IA.",14);
        nvidiaKeyState=label(SecretStore.hasNvidiaKey(this)?
            "Chave NVIDIA protegida já cadastrada.":
            "Nenhuma chave NVIDIA cadastrada.",14);
        nvidiaKeyState.setContentDescription("ai_nvidia_key_state");
        nvidiaKey=new EditText(this);
        nvidiaKey.setSingleLine(true);
        nvidiaKey.setTextColor(Color.WHITE);
        nvidiaKey.setHintTextColor(Color.LTGRAY);
        nvidiaKey.setHint("Cole sua chave da NVIDIA");
        nvidiaKey.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        nvidiaKey.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        nvidiaKey.setContentDescription("ai_nvidia_key");
        root.addView(nvidiaKey);
        nvidiaSave=button("Salvar chave NVIDIA","ai_save_nvidia_key",this::saveNvidiaKey);
        nvidiaTest=button("Testar conexão NVIDIA","ai_test_nvidia",this::testNvidia);
        button("Criar minha chave NVIDIA",null,
            ()->open("https://build.nvidia.com/"));
        button("Remover só a chave NVIDIA","ai_remove_nvidia_key",()-> {
            stopMeasurement();
            SecretStore.removeNvidia(this);
            nvidiaKey.setText("");
            nvidiaKeyState.setText("Chave NVIDIA removida.");
            ensureUsableMode();
            status.setText("Chave NVIDIA removida. As outras chaves e o GGUF foram preservados.");
        });
        label("Z.AI · reserva online",20);
        label("Modelo GLM-4.7-Flash gratuito, travado neste modelo para nunca cair em modelo pago da mesma chave. Crie a chave em z.ai; ela fica cifrada no aparelho. O envio só ocorre quando você aciona a IA.",14);
        zaiKeyState=label(SecretStore.hasZaiKey(this)?
            "Chave Z.AI protegida já cadastrada.":
            "Nenhuma chave Z.AI cadastrada.",14);
        zaiKeyState.setContentDescription("ai_zai_key_state");
        zaiKey=new EditText(this);
        zaiKey.setSingleLine(true);
        zaiKey.setTextColor(Color.WHITE);
        zaiKey.setHintTextColor(Color.LTGRAY);
        zaiKey.setHint("Cole sua chave da Z.AI");
        zaiKey.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        zaiKey.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        zaiKey.setContentDescription("ai_zai_key");
        root.addView(zaiKey);
        zaiSave=button("Salvar chave Z.AI","ai_save_zai_key",this::saveZaiKey);
        zaiTest=button("Testar conexão Z.AI","ai_test_zai",this::testZai);
        button("Criar minha chave Z.AI",null,
            ()->open("https://z.ai/"));
        button("Remover só a chave Z.AI","ai_remove_zai_key",()-> {
            stopMeasurement();
            SecretStore.removeZai(this);
            zaiKey.setText("");
            zaiKeyState.setText("Chave Z.AI removida.");
            ensureUsableMode();
            status.setText("Chave Z.AI removida. As outras chaves e o GGUF foram preservados.");
        });
        label("IA offline · comparar 3 modelos GGUF",20);
        label("O Gemma atual é preservado na posição 1. Importe Qwen na posição 2 e Gemma E4B na posição 3. Cada modelo pode ser ativado ou removido separadamente. A memória disponível e o espaço livre podem limitar a execução.",14);
        offlineSelector=new Spinner(this);
        String[] localChoices={
            "Posição 1 · sugestão: Gemma 4 E2B",
            "Posição 2 · sugestão: Qwen 3.5 2B, mais leve",
            "Posição 3 · sugestão: Gemma 4 E4B, pesado"
        };
        ArrayAdapter<String> localAdapter=new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item,localChoices);
        localAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        offlineSelector.setAdapter(localAdapter);
        String[] slots=ModelStore.SLOTS;
        for(int i=0;i<slots.length;i++) {
            if(slots[i].equals(ModelStore.selected(this)))offlineSelector.setSelection(i);
        }
        root.addView(offlineSelector,new LinearLayout.LayoutParams(-1,dp(48)));
        description=label(ModelStore.description(this),15);
        offlineSelector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View view,
                                                   int pos,long id) {
                if(description!=null&&!isDestroyed())
                    description.setText(ModelStore.description(ModelSettingsActivity.this,
                        ModelStore.SLOTS[pos])+"\nAtivo: "+
                        ModelStore.label(ModelStore.selected(ModelSettingsActivity.this)));
                if(remove!=null)remove.setEnabled(!busy&&!measuring&&
                    ModelStore.model(ModelSettingsActivity.this,
                        ModelStore.SLOTS[pos]).isFile());
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        activateOffline=button("Ativar modelo selecionado","ai_activate_local",()-> {
            if(busy||measuring)return;
            String slot=ModelStore.SLOTS[offlineSelector.getSelectedItemPosition()];
            if(!ModelStore.select(this,slot)) {
                status.setText("Importe o GGUF nesta posição antes de ativar.");
                return;
            }
            description.setText(ModelStore.description(this));
            status.setText("Modelo ativo: "+ModelStore.label(slot)+
                ". Selecione Offline e use Medir IA para comparar.");
        });
        add=button("Importar GGUF na posição selecionada","ai_import_selected_gguf",()-> {
            if(!busy&&!measuring)startActivityForResult(new Intent(
                Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE),41);
        });
        button("Onde baixar Qwen e Gemma E4B",null,()->{
            String[] options={
                "Qwen 3.5 2B Q4_K_M · aproximadamente 1,4 GB",
                "Gemma 4 E4B Q4_0 · aproximadamente 4,6 GB",
                "Gemma 4 E2B Q4_0"
            };
            new AlertDialog.Builder(this).setTitle("Baixar modelo para teste")
                .setItems(options,(dialog,which)-> {
                    if(which==0)open("https://huggingface.co/bartowski/Qwen_Qwen3.5-2B-GGUF/blob/main/Qwen_Qwen3.5-2B-Q4_K_M.gguf");
                    else if(which==1)open("https://huggingface.co/ggml-org/gemma-4-E4B-it-GGUF/blob/main/gemma-4-E4B-it-Q4_0.gguf");
                    else open("https://huggingface.co/ggml-org/gemma-4-E2B-it-GGUF/blob/main/gemma-4-E2B-it-Q4_0.gguf");
                }).setNegativeButton("Fechar",null).show();
        });
        remove=button("Remover só o modelo selecionado","ai_remove_selected_gguf",()-> {
            if(busy||measuring)return;
            String slot=ModelStore.SLOTS[offlineSelector.getSelectedItemPosition()];
            if(!ModelStore.model(this,slot).isFile())return;
            new AlertDialog.Builder(this)
                .setTitle("Remover "+ModelStore.label(slot)+"?")
                .setMessage("Somente este GGUF será apagado. Outros modelos, chaves e dicionário serão preservados.")
                .setPositiveButton("Remover",(dialog,which)-> {
                    ModelStore.removeSlot(this,slot);
                    description.setText(ModelStore.description(this,slot)+
                        "\nAtivo: "+ModelStore.label(ModelStore.selected(this)));
                    controls(false);
                }).setNegativeButton("Cancelar",null).show();
        });
        status=label("Os GGUF das outras posições são preservados ao importar, trocar ou excluir um modelo.",14);
        cancel=button("Cancelar importação",null,()-> {
            cancelled=true;
            status.setText("Cancelando…");
        });
        label("Medições no seu aparelho",20);
        label("Teste com uma frase sintética, usando o modo salvo acima. Mede tempo total e pico de memória amostrado. A energia, quando informada pelo Android, é do aparelho inteiro e não isola o teclado. Compare nas mesmas condições.",14);
        measure=button("Medir IA selecionada","ai_measure",this::startMeasurement);
        cancelMeasure=button("Cancelar medição","ai_cancel_measure",this::stopMeasurement);
        metrics=label(MeasurementHistory.describe(this),14);
        metrics.setContentDescription("ai_measurements");
        button("Copiar medições",null,()-> {
            ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Medições de IA",MeasurementHistory.describe(this)));
            Toast.makeText(this,"Medições copiadas.",Toast.LENGTH_SHORT).show();
        });
        label("Atualizações do Teclado BR",20);
        label("Verifique uma nova versão e instale por cima da atual, sem perder os modelos, palavras ou configurações. O download é feito pelo aplicativo, sem login no GitHub. A instalação é confirmada pelo Android.",14);
        button("Verificar e instalar atualização","ai_open_updater",()->
            startActivity(new Intent(this,UpdateActivity.class)));
        button("Aparência do teclado",null,()->startActivity(new Intent(this,AppearanceActivity.class)));
        button("Dicionário pessoal e backup",null,()->startActivity(new Intent(this,DictionaryActivity.class)));
        button("Atalhos de texto",null,()->startActivity(new Intent(this,ShortcutsActivity.class)));
        button("Voltar ao aplicativo",null,this::finish);
        controls(false);
    }
    private void ensureUsableMode() {
        if(AiPreferences.ONLINE.equals(AiPreferences.mode(this))&&
            !SecretStore.hasGeminiKey(this)&&!SecretStore.hasOpenRouterKey(this)&&
            !SecretStore.hasNvidiaKey(this)&&!SecretStore.hasZaiKey(this)&&!SecretStore.hasKey(this)) {
            AiPreferences.mode(this,AiPreferences.OFFLINE);
            for(int i=0;i<modes.getChildCount();i++) {
                RadioButton r=(RadioButton)modes.getChildAt(i);
                if(AiPreferences.OFFLINE.equals(r.getTag()))r.setChecked(true);
            }
        }
    }
    private void saveMode() {
        if(busy||measuring)return;
        int checked=modes.getCheckedRadioButtonId();
        if(checked==-1)return;
        String selected=(String)modes.findViewById(checked).getTag();
        if(AiPreferences.ONLINE.equals(selected)&&
            !SecretStore.hasGeminiKey(this)&&!SecretStore.hasOpenRouterKey(this)&&
            !SecretStore.hasNvidiaKey(this)&&!SecretStore.hasZaiKey(this)&&!SecretStore.hasKey(this)) {
            status.setText("Cadastre e salve sua chave Groq, NVIDIA, Z.AI, OpenRouter ou Gemini.");
            return;
        }
        save.setEnabled(false);
        worker.execute(()-> {
            boolean saved=false;
            try {AiPreferences.mode(this,selected);saved=true;}
            catch(Exception ignored){}
            final boolean result=saved;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                status.setText(result?"Modo salvo: "+AiPreferences.label(this):
                    "Não foi possível salvar o modo.");
                save.setEnabled(true);
            });
        });
    }
    private void saveGeminiModel() {
        if(busy||measuring)return;
        String model=geminiModelSelector.getSelectedItemPosition()==1?
            GeminiClient.BACKUP_MODEL:GeminiClient.MODEL;
        if(AiPreferences.geminiModel(this,model))
            geminiTestState.setText("Modelo selecionado: "+model+
                ". Esse ajuste vale apenas para testes. A revisão tenta Groq, NVIDIA, Z.AI, OpenRouter e Gemini por último.");
        else geminiTestState.setText("Não foi possível salvar o modelo Gemini.");
    }
    private void testGemini() {
        if(busy||measuring||!geminiTest.isEnabled())return;
        if(!SecretStore.hasGeminiKey(this)) {
            geminiTestState.setText("Salve sua chave Gemini antes de testar.");
            return;
        }
        // Test exactly what is currently selected. Do not silently reuse the prior model.
        final String model=geminiModelSelector.getSelectedItemPosition()==1?
            GeminiClient.BACKUP_MODEL:GeminiClient.MODEL;
        if(!AiPreferences.geminiModel(this,model)) {
            geminiTestState.setText("Não foi possível salvar o modelo selecionado.");
            return;
        }
        geminiTest.setEnabled(false);
        geminiProbe.setEnabled(false);
        geminiModelSave.setEnabled(false);
        geminiModelSelector.setEnabled(false);
        geminiTestState.setText("Verificando acesso à API do Google para "+model+"…");
        worker.execute(()-> {
            String message;
            boolean modelAccessConfirmed=false;
            long started=SystemClock.elapsedRealtime();
            try {
                String key=SecretStore.readGemini(this);
                java.util.function.BooleanSupplier interrupted=
                    ()->Thread.currentThread().isInterrupted();
                GeminiClient.verifyAccess(model,key,interrupted);
                modelAccessConfirmed=true;
                runOnUiThread(()-> {
                    if(!isDestroyed())geminiTestState.setText(
                        "API do Google respondeu para "+model+
                        ". Testando geração de uma frase fictícia…");
                });
                GeminiClient client=new GeminiClient(model,key,interrupted);
                InferenceResult answer=client.generate(
                    "Corrija apenas ortografia e pontuação: Eu nao sei.",96,s->{});
                if(answer.text==null||answer.text.trim().isEmpty())
                    throw new java.io.IOException("Resposta vazia.");
                long elapsed=Math.max(1,(SystemClock.elapsedRealtime()-started)/1000);
                message="Gemini FUNCIONOU: "+model+" respondeu em "+elapsed+
                    " s. A chave e a geração de texto estão funcionando. "+
                    "Tempos: "+client.timing()+". Ordem automática 3.8 → 3.6 → Groq fixa. Sem Groq neste teste.";
            }
            catch(Exception error) {
                String reason=GeminiClient.diagnostic(error);
                message=(modelAccessConfirmed?
                    "A API do Google respondeu, mas a geração falhou: ":
                    "Não foi possível confirmar acesso à API: ")+
                    reason+". Modelo testado: "+model+
                    ". O teste NÃO acionou Groq. Nenhuma chave ou texto pessoal foi exibido.";
            }
            final String info=message;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                geminiTestState.setText(info);
                geminiTest.setEnabled(!busy&&!measuring);
                geminiProbe.setEnabled(!busy&&!measuring);
                geminiModelSave.setEnabled(!busy&&!measuring);
                geminiModelSelector.setEnabled(!busy&&!measuring);
            });
        });
    }
    /** Uses only a fixed synthetic prompt; never reads any user composition. */
    private void probeGemini38() {
        if(busy||measuring||!geminiProbe.isEnabled())return;
        if(!SecretStore.hasGeminiKey(this)) {
            geminiTestState.setText("Salve sua chave Gemini antes do diagnóstico.");
            return;
        }
        geminiTest.setEnabled(false);
        geminiProbe.setEnabled(false);
        geminiModelSave.setEnabled(false);
        geminiModelSelector.setEnabled(false);
        geminiTestState.setText("Diagnóstico mínimo: Gemini 3.8, texto fictício curto, sem Groq…");
        worker.execute(()-> {
            String message;
            try {
                String key=SecretStore.readGemini(this);
                java.util.function.BooleanSupplier interrupted=
                    ()->Thread.currentThread().isInterrupted();
                GeminiClient client=new GeminiClient(GeminiClient.MODEL,key,interrupted);
                InferenceResult response=client.generateMinimalProbe();
                if(response.text==null||response.text.trim().isEmpty())
                    throw new java.io.IOException("Resposta vazia");
                message="Gemini 3.8 GEROU texto no teste mínimo. "+
                    client.timing()+". Sem acesso a textos pessoais e sem Groq.";
            }
            catch(Exception error) {
                message="Gemini 3.8 não concluiu o teste mínimo: "+
                    GeminiClient.diagnostic(error)+
                    ". Sem Groq e sem conteúdo pessoal. O teste não confirma a causa externa.";
            }
            final String result=message;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                geminiTestState.setText(result);
                geminiTest.setEnabled(!busy&&!measuring);
                geminiProbe.setEnabled(!busy&&!measuring);
                geminiModelSave.setEnabled(!busy&&!measuring);
                geminiModelSelector.setEnabled(!busy&&!measuring);
            });
        });
    }

    private void saveGeminiKey() {
        if(busy||measuring)return;
        String secret=geminiKey.getText().toString().trim();
        if(secret.isEmpty()) {
            geminiKeyState.setText("Cole sua chave Gemini antes de salvar.");
            return;
        }
        geminiSave.setEnabled(false);
        geminiKeyState.setText("Salvando chave Gemini no aparelho…");
        worker.execute(()-> {
            boolean stored=false;
            try {
                SecretStore.saveGemini(this,secret);
                stored=secret.equals(SecretStore.readGemini(this));
            } catch(Exception ignored){}
            final boolean success=stored;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                if(success) {
                    geminiKey.setText("");
                    geminiKeyState.setText("Chave Gemini salva e protegida no aparelho.");
                    status.setText("Gemini configurado. Para usar online, selecione Automático e toque em Salvar modo de IA.");
                } else geminiKeyState.setText("Não foi possível salvar a chave Gemini. Confira a chave e tente novamente.");
                geminiSave.setEnabled(true);
            });
        });
    }
    private void saveGroqKey() {
        if(busy||measuring)return;
        String secret=key.getText().toString().trim();
        if(secret.isEmpty()) {
            keyState.setText("Cole uma chave Groq para salvar.");
            return;
        }
        groqSave.setEnabled(false);
        keyState.setText("Salvando chave Groq no aparelho…");
        worker.execute(()-> {
            boolean stored=false;
            try {
                SecretStore.save(this,secret);
                stored=secret.equals(SecretStore.read(this));
            } catch(Exception ignored){}
            final boolean success=stored;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                if(success) {
                    key.setText("");
                    keyState.setText("Chave Groq salva e protegida no aparelho.");
                    status.setText("Groq configurada como primeira IA online.");
                } else keyState.setText("Não foi possível salvar a chave Groq. Confira a chave e tente novamente.");
                groqSave.setEnabled(true);
            });
        });
    }
    private String chosenRouterModel() {
        int position=routerModelSelector.getSelectedItemPosition();
        return position==1?OpenRouterClient.QWEN:
            position==2?OpenRouterClient.NEMOTRON:OpenRouterClient.FREE;
    }
    private void saveOpenRouterModel() {
        if(busy||measuring)return;
        status.setText(AiPreferences.openRouterModel(this,chosenRouterModel())?
            "Modelo OpenRouter escolhido: "+chosenRouterModel():
            "Não foi possível salvar o modelo OpenRouter.");
    }
    private void saveOpenRouterKey() {
        if(busy||measuring)return;
        String secret=routerKey.getText().toString().trim();
        if(secret.isEmpty()) {
            routerKeyState.setText("Cole sua chave OpenRouter antes de salvar.");
            return;
        }
        routerSave.setEnabled(false);
        worker.execute(()-> {
            boolean success=false;
            try {
                SecretStore.saveOpenRouter(this,secret);
                success=secret.equals(SecretStore.readOpenRouter(this));
            }catch(Exception ignored){}
            final boolean stored=success;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                routerKey.setText("");
                routerKeyState.setText(stored?
                    "Chave OpenRouter salva e protegida no aparelho.":
                    "Não foi possível salvar a chave OpenRouter.");
                if(stored)status.setText("OpenRouter pronto como reserva online.");
                routerSave.setEnabled(true);
            });
        });
    }
    private void testOpenRouter() {
        if(busy||measuring||!routerTest.isEnabled())return;
        if(!SecretStore.hasOpenRouterKey(this)) {
            status.setText("Salve a chave OpenRouter antes de testar.");
            return;
        }
        final String model=chosenRouterModel();
        if(!AiPreferences.openRouterModel(this,model)) {
            status.setText("Não foi possível salvar o modelo do teste.");
            return;
        }
        routerTest.setEnabled(false);
        routerModelSave.setEnabled(false);
        routerModelSelector.setEnabled(false);
        status.setText("Testando OpenRouter com frase fictícia…");
        worker.execute(()-> {
            String output;
            try {
                String secret=SecretStore.readOpenRouter(this);
                InferenceResult response=new OpenRouterClient(secret,model,
                    ()->Thread.currentThread().isInterrupted())
                    .generate("Corrija apenas: Eu nao sei.",80,s->{});
                output="OpenRouter respondeu: "+response.backend+
                    ". Teste fictício concluído sem acionar as outras IAs.";
            }
            catch(Exception e) {
                output="OpenRouter não concluiu: "+OpenRouterClient.diagnostic(e)+
                    ". Nenhuma chave ou texto pessoal foi exibido.";
            }
            final String info=output;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                status.setText(info);
                routerTest.setEnabled(!busy&&!measuring);
        nvidiaSave.setEnabled(!busy&&!measuring);
        nvidiaTest.setEnabled(!busy&&!measuring);
                routerModelSave.setEnabled(!busy&&!measuring);
                routerModelSelector.setEnabled(!busy&&!measuring);
            });
        });
    }
    private void saveNvidiaKey() {
        if(busy||measuring)return;
        String secret=nvidiaKey.getText().toString().trim();
        if(secret.isEmpty()) {
            nvidiaKeyState.setText("Cole sua chave NVIDIA antes de salvar.");
            return;
        }
        nvidiaSave.setEnabled(false);
        worker.execute(()-> {
            boolean success=false;
            try {
                SecretStore.saveNvidia(this,secret);
                success=secret.equals(SecretStore.readNvidia(this));
            }catch(Exception ignored){}
            final boolean stored=success;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                nvidiaKey.setText("");
                nvidiaKeyState.setText(stored?
                    "Chave NVIDIA salva e protegida no aparelho.":
                    "Não foi possível salvar a chave NVIDIA.");
                if(stored)status.setText("NVIDIA pronta como reserva online.");
                nvidiaSave.setEnabled(true);
            });
        });
    }
    private void testNvidia() {
        if(busy||measuring||!nvidiaTest.isEnabled())return;
        if(!SecretStore.hasNvidiaKey(this)) {
            status.setText("Salve a chave NVIDIA antes de testar.");
            return;
        }
        nvidiaTest.setEnabled(false);
        status.setText("Testando NVIDIA com frase fictícia…");
        worker.execute(()-> {
            String output;
            try {
                String secret=SecretStore.readNvidia(this);
                InferenceResult response=new NvidiaClient(secret,
                    ()->Thread.currentThread().isInterrupted())
                    .generate("Corrija apenas: Eu nao sei.",80,s->{});
                output="NVIDIA respondeu: "+response.backend+
                    ". Teste fictício concluído sem acionar as outras IAs.";
            }
            catch(Exception e) {
                output="NVIDIA não concluiu: "+NvidiaClient.diagnostic(e)+
                    ". Nenhuma chave ou texto pessoal foi exibido.";
            }
            final String info=output;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                status.setText(info);
                nvidiaTest.setEnabled(!busy&&!measuring);
            });
        });
    }
    private void saveZaiKey() {
        if(busy||measuring)return;
        String secret=zaiKey.getText().toString().trim();
        if(secret.isEmpty()) {
            zaiKeyState.setText("Cole sua chave Z.AI antes de salvar.");
            return;
        }
        zaiSave.setEnabled(false);
        worker.execute(()-> {
            boolean success=false;
            try {
                SecretStore.saveZai(this,secret);
                success=secret.equals(SecretStore.readZai(this));
            }catch(Exception ignored){}
            final boolean stored=success;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                zaiKey.setText("");
                zaiKeyState.setText(stored?
                    "Chave Z.AI salva e protegida no aparelho.":
                    "Não foi possível salvar a chave Z.AI.");
                if(stored)status.setText("Z.AI pronta como reserva online.");
                zaiSave.setEnabled(true);
            });
        });
    }
    private void testZai() {
        if(busy||measuring||!zaiTest.isEnabled())return;
        if(!SecretStore.hasZaiKey(this)) {
            status.setText("Salve a chave Z.AI antes de testar.");
            return;
        }
        zaiTest.setEnabled(false);
        status.setText("Testando Z.AI com frase fictícia…");
        worker.execute(()-> {
            String output;
            try {
                String secret=SecretStore.readZai(this);
                InferenceResult response=new ZaiClient(secret,
                    ()->Thread.currentThread().isInterrupted())
                    .generate("Corrija apenas: Eu nao sei.",80,s->{});
                output="Z.AI respondeu: "+response.backend+
                    ". Teste fictício concluído sem acionar as outras IAs.";
            }
            catch(Exception e) {
                output="Z.AI não concluiu: "+ZaiClient.diagnostic(e)+
                    ". Nenhuma chave ou texto pessoal foi exibido.";
            }
            final String info=output;
            runOnUiThread(()-> {
                if(isDestroyed())return;
                status.setText(info);
                zaiTest.setEnabled(!busy&&!measuring);
            });
        });
    }
    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
        }
        catch(ActivityNotFoundException e) {
            status.setText("Abra o link em um navegador.");
        }
    }
    private void controls(boolean importing) {
        busy=importing;
        add.setEnabled(!busy&&!measuring);
        remove.setEnabled(!busy&&!measuring&&ModelStore.model(this,
            ModelStore.SLOTS[offlineSelector.getSelectedItemPosition()]).isFile());
        offlineSelector.setEnabled(!busy&&!measuring);
        activateOffline.setEnabled(!busy&&!measuring);
        cancel.setEnabled(busy);
        save.setEnabled(!busy&&!measuring);
        geminiSave.setEnabled(!busy&&!measuring);
        groqSave.setEnabled(!busy&&!measuring);
        routerSave.setEnabled(!busy&&!measuring);
        routerTest.setEnabled(!busy&&!measuring);
        nvidiaSave.setEnabled(!busy&&!measuring);
        nvidiaTest.setEnabled(!busy&&!measuring);
        zaiSave.setEnabled(!busy&&!measuring);
        zaiTest.setEnabled(!busy&&!measuring);
        routerModelSave.setEnabled(!busy&&!measuring);
        routerModelSelector.setEnabled(!busy&&!measuring);
        geminiTest.setEnabled(!busy&&!measuring);
        geminiProbe.setEnabled(!busy&&!measuring);
        geminiModelSave.setEnabled(!busy&&!measuring);
        geminiModelSelector.setEnabled(!busy&&!measuring);
        measure.setEnabled(!busy&&!measuring);
        cancelMeasure.setEnabled(measuring);
    }
    private final ServiceConnection connection=new ServiceConnection() {
        public void onServiceConnected(ComponentName name,IBinder binder) {
            engine=new Messenger(binder);
            if(measuring&&!isDestroyed())sendMeasurement();
        }
        public void onServiceDisconnected(ComponentName name) {
            engine=null;
            if(measuring) {
                measuring=false;
                controls(busy);
                if(offlineAttempt) {
                    String failed=ModelStore.label(ModelStore.selected(
                        ModelSettingsActivity.this));
                    String restored=ModelStore.restoreAfterFailure(
                        ModelSettingsActivity.this);
                    description.setText(ModelStore.description(
                        ModelSettingsActivity.this));
                    status.setText("Este modelo não abre neste aparelho: "+failed+
                        (restored==null?". Escolha outro modelo offline.":
                        ". Voltei para "+ModelStore.label(restored)+"."));
                }
                else status.setText("Medição interrompida.");
                offlineAttempt=false;
            }
        }
    };
    private void startMeasurement() {
        if(busy||measuring)return;
        measuring=true;
        offlineAttempt=AiPreferences.OFFLINE.equals(AiPreferences.mode(this));
        controls(false);
        status.setText("Preparando medição…");
        bound=bindService(new Intent(this,WritingEngineService.class),connection,BIND_AUTO_CREATE);
        if(!bound) {
            measuring=false;
            controls(false);
            status.setText("Não foi possível iniciar o motor.");
        }
    }
    private void sendMeasurement() {
        ResultReceiver receiver=new ResultReceiver(new Handler(Looper.getMainLooper())) {
            protected void onReceiveResult(int code,Bundle data) {
                if(!measuring||isDestroyed())return;
                if(code==4) {
                    String progress=data.getString("text");
                    if(progress!=null&&(progress.contains("aparelho")||
                        progress.contains("Offline")))offlineAttempt=true;
                    status.setText(progress);
                }
                else if(code==2) {
                    MeasurementHistory.add(ModelSettingsActivity.this,data);
                    metrics.setText(MeasurementHistory.describe(ModelSettingsActivity.this));
                    status.setText("Medição concluída. Isso não é uma avaliação automática da qualidade da resposta.");
                    stopMeasurement();
                }
                else if(code==3) {
                    status.setText(data.getString("text"));
                    stopMeasurement();
                }
            }
        };
        Parcel parcel=Parcel.obtain();
        try {
            receiver.writeToParcel(parcel,0);
            parcel.setDataPosition(0);
            Bundle data=new Bundle();
            data.putParcelable("receiver",ResultReceiver.CREATOR.createFromParcel(parcel));
            data.putString("mode",AiPreferences.mode(this));
            data.putString("task","Ortografia e gramática");
            data.putString("prompt",PromptBuilder.build("Ortografia e gramática","","","Eu nao sei o que fazer hoje."));
            data.putInt("limit",128);
            data.putBoolean("benchmark",true);
            Message message=Message.obtain(null,1);
            message.setData(data);
            engine.send(message);
        }
        catch(Exception e) {
            status.setText("Não foi possível iniciar a medição.");
            stopMeasurement();
        }
        finally {
            parcel.recycle();
        }
    }
    private void stopMeasurement() {
        measuring=false;
        if(engine!=null)try {
            engine.send(Message.obtain(null,2));
        }
        catch(RemoteException ignored) {
        }
        if(bound) {
            try {
                unbindService(connection);
            }
            catch(IllegalArgumentException ignored) {
            }
            bound=false;
        }
        engine=null;
        if(add!=null&&measure!=null)controls(busy);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=41||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        final String selectedSlot=ModelStore.SLOTS[offlineSelector.getSelectedItemPosition()];
        cancelled=false;
        controls(true);
        status.setText("Importando…");
        worker.execute(()-> {
            try {
                ModelStore.importFile(this,uri,(n,total)-> {
                    runOnUiThread(()-> {
                        if(!isDestroyed())status.setText("Importando: "+n/1048576+" MB"+(total>0?" de "+total/1048576+" MB":""));
                    });
                    return !cancelled;
                },selectedSlot);
                runOnUiThread(()-> {
                    if(!isDestroyed()) {
                        ModelStore.select(this,selectedSlot);
                        description.setText(ModelStore.description(this,selectedSlot)+
                            "\nAtivo: "+ModelStore.label(ModelStore.selected(this)));
                        status.setText("Modelo importado na posição selecionada. Os outros permanecem armazenados.");
                        controls(false);
                    }
                });
            }
            catch(Exception e) {
                runOnUiThread(()-> {
                    if(!isDestroyed()) {
                        status.setText("Não foi possível importar: "+e.getMessage());
                        controls(false);
                    }
                });
            }
        });
    }
    @Override protected void onDestroy() {
        cancelled=true;
        stopMeasurement();
        worker.shutdownNow();
        super.onDestroy();
    }
}

