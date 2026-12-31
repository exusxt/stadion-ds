package com.teamhippodrome.stadion;

import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

// Optional fourth tab. No polling when another tab is selected.
final class PanelTools {
    static native boolean enabled();
    private static native int[] settings();
    private static native void change(int key,int value);
    private static native int[] metrics();
    static native byte[] report();

    static final Executor worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final BattlePanel.Board board;
    private final String[] labels;
    private final int[] values;
    private int fps=-1, ram=-1;
    private long nextSample;
    private boolean sampling;
    private static final int TEXT=0xffe6e9ee, GOLD=0xfff0b429, DIM=0xffa4afbe;

    PanelTools(BattlePanel.Board board,int region) {
        this.board=board;
        values=settings();
        String words;
        switch(region) {
            case 5: words="Outils|Général|Musique|Effets|Voix|Game Boy|Son|Muet en arrière-plan|Délai audio|Court|Normal|Long|Exporter le diagnostic|Diagnostic enregistré|Échec de l’export"; break;
            case 6: words="Werkzeuge|Gesamt|Musik|Effekte|Stimmen|Game Boy|Ton|Im Hintergrund stumm|Tonverzögerung|Kurz|Normal|Lang|Diagnose exportieren|Diagnose gespeichert|Export fehlgeschlagen"; break;
            case 7: words="Herramientas|General|Música|Efectos|Voces|Game Boy|Sonido|Silenciar en segundo plano|Retardo de sonido|Corto|Normal|Largo|Exportar diagnóstico|Diagnóstico guardado|Error al exportar"; break;
            case 8: words="Strumenti|Generale|Musica|Effetti|Voci|Game Boy|Audio|Silenzia in background|Ritardo audio|Breve|Normale|Lungo|Esporta diagnostica|Diagnostica salvata|Esportazione fallita"; break;
            case 9: words="ツール|全体|音楽|効果音|ボイス|ゲームボーイ|音声|バックグラウンドで消音|音の遅延|短い|標準|長い|診断をエクスポート|診断を保存しました|保存できませんでした"; break;
            default: words="Tools|Master|Music|Effects|Voices|Game Boy|Sound|Mute in background|Sound delay|Short|Normal|Long|Export diagnostics|Diagnostics saved|Export failed";
        }
        labels=words.split("[|]");
    }

    String title() { return labels[0]; }

    void update(long now) {
        if (sampling || now<nextSample) return;
        nextSample=now+1000;
        sampling=true;
        worker.execute(()->{
            int[] m=metrics();
            ui.post(()->{
                sampling=false;
                if (!board.isAttachedToWindow() || m==null) return;
                fps=m[0];
                ram=m[1];
                board.invalidate();
            });
        });
    }

    private void set(int key,int value) {
        if (values[key]==value) return;
        change(key,value);
        values[key]=value;
    }

    private void toggle(Pokedex dex,Canvas c,int key,String label,int x,int y,int width) {
        boolean on=values[key]!=0;
        dex.button(c,x,y,width,58,(on?"✓  ":"○  ")+label,on,()->set(key,on?0:1));
    }

    void draw(Pokedex dex,Canvas c) {
        board.label(c,"FPS   "+(fps<0?"—":fps),26,41,160,29,GOLD);
        board.label(c,"RAM   "+(ram<0?"—":ram+" MiB"),197,41,246,26,TEXT);
        dex.button(c,459,10,327,60,labels[12],false,()->board.activity.exportDiagnostics(labels[13],labels[14]));
        for (int i=0;i<5;i++) {
            final int key=i;
            int y=93+i*85;
            board.label(c,labels[i+1],22,y+30,135,23,TEXT);
            dex.button(c,164,y,78,60,"−",false,()->set(key,Math.max(0,values[key]-5)));
            board.label(c,values[i]+"%",258,y+30,80,23,GOLD);
            dex.button(c,340,y,78,60,"+",false,()->set(key,Math.min(100,values[key]+5)));
        }
        toggle(dex,c,5,labels[6],459,93,327);
        toggle(dex,c,6,labels[7],459,166,327);
        board.label(c,labels[8],459,268,320,22,DIM);
        for (int i=0;i<3;i++) {
            final int delay=i==0?1:i==1?0:2;
            dex.button(c,459+i*111,298,105,58,labels[9+i],values[7]==delay,()->set(7,delay));
        }
        toggle(dex,c,8,"OLED",459,433,327);
    }
}
