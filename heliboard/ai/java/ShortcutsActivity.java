// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.app.*;
import android.os.*;
import android.graphics.Color;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
/** Register short words that expand into phrases while typing, like Samsung. */
public final class ShortcutsActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout root,rows;
    private TextView status;
    private EditText shortcutInput,phraseInput;
    private boolean busy;
    private Button button(String text,Runnable action) {
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setOnClickListener(v-> {
            if(!busy)action.run();
        });
        root.addView(b,new LinearLayout.LayoutParams(-1,-2));
        return b;
    }
    private TextView label(String text,int size) {
        TextView v=new TextView(this);
        v.setTextColor(Color.WHITE);
        v.setTextSize(size);
        v.setText(text);
        root.addView(v);
        return v;
    }
    private EditText field(String hint,String description,boolean multiline) {
        EditText e=new EditText(this);
        e.setSingleLine(!multiline);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.LTGRAY);
        e.setHint(hint);
        e.setContentDescription(description);
        root.addView(e,new LinearLayout.LayoutParams(-1,-2));
        return e;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        root=new LinearLayout(this);
        root.setOrientation(1);
        float density=getResources().getDisplayMetrics().density;
        SettingsLayout.insets(root,(int)(20*density));
        root.setBackgroundColor(0xff17191e);
        setContentView(root);
        label("Atalhos de texto",24).setContentDescription("shortcuts_title");
        label("Cadastre uma palavrinha e uma frase. Ao digitar a palavrinha e um espaço ou pontuação, ela vira a frase inteira. Apagar logo depois desfaz. Não funciona em campo de senha.",14);
        shortcutInput=field("Palavrinha (ex.: meuemail)","shortcuts_shortcut",false);
        phraseInput=field("Frase (ex.: seu e-mail completo)","shortcuts_phrase",true);
        button("Adicionar atalho",()->save(shortcutInput.getText().toString(),phraseInput.getText().toString(),null))
                .setContentDescription("shortcuts_add");
        status=label("Carregando…",13);
        ScrollView scroll=new ScrollView(this);
        rows=new LinearLayout(this);
        rows.setOrientation(1);
        scroll.addView(rows);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        button("Voltar",this::finish).setContentDescription("shortcuts_back");
        reload();
    }
    private void save(String rawShortcut,String rawPhrase,String replacing) {
        String shortcut=TextShortcuts.normalizeShortcut(rawShortcut);
        String phrase=TextShortcuts.normalizePhrase(rawPhrase);
        if(shortcut==null) {
            status.setText("A palavrinha precisa ter só letras e números, sem espaço, até 32 caracteres.");
            return;
        }
        if(phrase==null) {
            status.setText("Escreva a frase do atalho (até 500 caracteres).");
            return;
        }
        busy=true;
        worker.execute(()-> {
            try {
                if(replacing!=null&&!replacing.equals(shortcut))TextShortcuts.delete(this,replacing);
                TextShortcuts.save(this,shortcut,phrase);
                runOnUiThread(()-> {
                    shortcutInput.setText("");
                    phraseInput.setText("");
                    reload();
                });
            }
            catch(Exception e) {
                failed("Não foi possível salvar o atalho.");
            }
        });
    }
    private void reload() {
        busy=true;
        worker.execute(()-> {
            try {
                TextShortcuts.invalidate();
                List<String[]> entries=TextShortcuts.list(this);
                runOnUiThread(()-> {
                    if(isDestroyed())return;
                    busy=false;
                    status.setText(entries.isEmpty()
                            ? "Nenhum atalho ainda. Cadastre o primeiro acima."
                            : entries.size()+(entries.size()==1?" atalho":" atalhos")+" · toque para editar ou apagar");
                    render(entries);
                });
            }
            catch(Exception e) {
                failed("Não foi possível ler os atalhos.");
            }
        });
    }
    private void render(List<String[]> entries) {
        rows.removeAllViews();
        for(String[] entry:entries) {
            Button b=new Button(this);
            b.setAllCaps(false);
            b.setGravity(android.view.Gravity.LEFT|android.view.Gravity.CENTER_VERTICAL);
            b.setText(entry[0]+"  →  "+entry[1]);
            b.setContentDescription("shortcut_"+entry[0]);
            b.setOnClickListener(v->edit(entry[0],entry[1]));
            rows.addView(b,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private void edit(String shortcut,String phrase) {
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(1);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad,pad,0);
        EditText shortcutField=new EditText(this);
        shortcutField.setSingleLine(true);
        shortcutField.setText(shortcut);
        shortcutField.setHint("Palavrinha");
        form.addView(shortcutField);
        EditText phraseField=new EditText(this);
        phraseField.setText(phrase);
        phraseField.setHint("Frase");
        form.addView(phraseField);
        new AlertDialog.Builder(this).setTitle("Editar atalho").setView(form)
                .setPositiveButton("Salvar",(dialog,which)->save(
                        shortcutField.getText().toString(),phraseField.getText().toString(),shortcut))
                .setNeutralButton("Apagar",(dialog,which)-> {
                    busy=true;
                    worker.execute(()-> {
                        try {
                            TextShortcuts.delete(this,shortcut);
                            runOnUiThread(this::reload);
                        }
                        catch(Exception e) {
                            failed("Não foi possível apagar o atalho.");
                        }
                    });
                })
                .setNegativeButton("Cancelar",null).show();
    }
    private void failed(String message) {
        runOnUiThread(()-> {
            if(!isDestroyed()) {
                busy=false;
                status.setText(message);
            }
        });
    }
    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
