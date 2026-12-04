package dev.rys.keys;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.Locale;

public class Settings extends Activity {
    private static final int[][] THEMES={
        {0xff152321,0xff29423d,0xfff1f6ed,0xff9addae},
        {0xffeee8e1,0xfffffcf7,0xff30271f,0xff97551e},
        {0xff211c30,0xff39304c,0xfffaf1ff,0xffd3a7ff}
    };
    static final int ENTER_ICON=4, SPECIAL_BACKGROUND=5;
    private static final String[] FIELDS={"Keyboard background","Key background","Key labels","Accent and swipe trail",
        "Enter symbol","Special key background"};
    private SharedPreferences prefs;
    private LinearLayout body,preview;
    private final Button[] fields=new Button[FIELDS.length];

    static int color(SharedPreferences prefs,int index) {
        if(index==ENTER_ICON) return prefs.getInt("color"+index,Color.luminance(color(prefs,3))>.179f?Color.BLACK:Color.WHITE);
        if(index==SPECIAL_BACKGROUND) return prefs.getInt("color"+index,darker(color(prefs,1)));
        return prefs.getInt("color"+index,THEMES[0][index]);
    }
    static int darker(int base) {
        return Color.rgb(Math.round(Color.red(base)*.72f),Math.round(Color.green(base)*.72f),Math.round(Color.blue(base)*.72f));
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("keys",MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(24),dp(20),dp(32));scroll.addView(body);setContentView(scroll);
        heading("keyboard",32);
        button("Enable keyboard",()->startActivity(new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button("Choose input method",()->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        EditText test=new EditText(this);test.setHint("Try your keyboard");test.setSingleLine(false);body.setFocusableInTouchMode(true);body.addView(test);
        heading("Languages",22);
        TextView help=new TextView(this);
        help.setText("Tap the globe to switch languages. Settings and Clipboard are at the ends of the suggestion row.");
        body.addView(help);
        addLanguages();
        heading("Appearance",22);
        preview=new LinearLayout(this);preview.setOrientation(LinearLayout.VERTICAL);
        preview.setPadding(dp(8),dp(8),dp(8),dp(8));body.addView(preview);
        LinearLayout presets=new LinearLayout(this);body.addView(presets);
        String[] names={"Pine","Sand","Dusk"};
        for(int i=0;i<names.length;i++){
            final int theme=i;
            Button b=new Button(this);b.setText(names[i]);b.setAllCaps(false);
            presets.addView(b,new LinearLayout.LayoutParams(0,-2,1));
            b.setOnClickListener(v->{
                SharedPreferences.Editor edit=prefs.edit();
                for(int j=0;j<THEMES[theme].length;j++) edit.putInt("color"+j,THEMES[theme][j]);
                edit.remove("color"+ENTER_ICON).remove("color"+SPECIAL_BACKGROUND);
                edit.apply();updatePreview();
            });
        }
        for(int i=0;i<fields.length;i++){final int index=i;fields[i]=button("",()->editColor(index));}
        for(Control control:Control.values()) slider(control);
        heading("Typing",22);
        TextView capsLabel=new TextView(this);capsLabel.setText("Auto-capitalization");body.addView(capsLabel);
        Spinner caps=new Spinner(this);caps.setContentDescription(capsLabel.getText());
        String[] modes={"Off","Start of sentences","Every word"};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,modes);
        caps.setAdapter(adapter);caps.setSelection(prefs.getInt("autoCaps",Capitalization.OFF));body.addView(caps);
        caps.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent,View v,int position,long id) {
                prefs.edit().putInt("autoCaps",position).apply();
            }
        });
        Switch symbols=new Switch(this);symbols.setText("Special symbols on letter keys");
        symbols.setChecked(prefs.getBoolean("letterSymbols",true));symbols.setMinimumHeight(dp(48));body.addView(symbols);
        symbols.setOnCheckedChangeListener((v,b)->prefs.edit().putBoolean("letterSymbols",b).apply());
        Switch deleteWord=new Switch(this);
        deleteWord.setText("Backspace deletes the whole swiped word");
        deleteWord.setChecked(prefs.getBoolean("deleteSwipeWord",false));
        deleteWord.setMinimumHeight(dp(48));body.addView(deleteWord);
        deleteWord.setOnCheckedChangeListener((v,b)->prefs.edit().putBoolean("deleteSwipeWord",b).apply());
        Switch learn=new Switch(this);learn.setText("Learn frequently used words");
        learn.setChecked(prefs.getBoolean("learn",true));learn.setMinimumHeight(dp(48));body.addView(learn);
        learn.setOnCheckedChangeListener((v,b)->prefs.edit().putBoolean("learn",b).apply());
        Switch haptic=new Switch(this);haptic.setText("Vibrate on keypress");haptic.setChecked(prefs.getBoolean("haptic",true));
        haptic.setMinimumHeight(dp(48));body.addView(haptic);
        haptic.setOnCheckedChangeListener((v,b)->prefs.edit().putBoolean("haptic",b).apply());
        updatePreview();
    }
    private void addLanguages() {
        int mask=prefs.getInt("languages",1);
        Switch[] switches=new Switch[Layout.LANG.length];
        for(int i=0;i<switches.length;i++) {
            final int bit=1<<i;
            Switch toggle=new Switch(this);switches[i]=toggle;
            toggle.setText(Layout.LABEL[i]);toggle.setChecked((mask & bit)!=0);
            toggle.setMinimumHeight(dp(48));body.addView(toggle);
            toggle.setEnabled(mask!=bit);
            toggle.setOnCheckedChangeListener((v,on)->{
                int before=prefs.getInt("languages",1);
                int after=on?before|bit:before & ~bit;
                prefs.edit().putInt("languages",after).apply();
                for(int j=0;j<switches.length;j++) switches[j].setEnabled(after!=(1<<j));
            });
        }
    }
    private void slider(Control control) {
        TextView label=new TextView(this);
        label.setPadding(0,dp(10),0,0);body.addView(label);
        SeekBar bar=new SeekBar(this);bar.setMax(control.max-control.min);
        int value=control.read(prefs);
        label.setText(control.format(value));
        bar.setContentDescription(control.label);bar.setProgress(value-control.min);body.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
            public void onProgressChanged(SeekBar b,int progress,boolean fromUser) {
                int next=control.min+progress;
                label.setText(control.format(next));
                if(fromUser) {
                    prefs.edit().putInt(control.name(),next).apply();
                    if(control==Control.GAP_X || control==Control.GAP_Y || control==Control.LETTER_WIDTH || control==Control.LETTER_WEIGHT) updatePreview();
                }
            }
        });
    }
    private void heading(String text,int size){
        TextView title=new TextView(this);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setTextSize(size);title.setText(text);
        title.setPadding(0,dp(12),0,dp(8));body.addView(title);
    }
    private Button button(String text,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);body.addView(b);b.setOnClickListener(v->action.run());return b;
    }
    private String hex(int i){return String.format(Locale.ROOT,"#%06X",color(prefs,i)&0xffffff);}
    private void updatePreview(){
        preview.removeAllViews();preview.setBackgroundColor(color(prefs,0));
        int gapX=dp(Control.GAP_X.read(prefs)), gapY=dp(Control.GAP_Y.read(prefs));
        for(String sample:new String[]{"AS7$","⇧ZX↵"}){
            LinearLayout row=new LinearLayout(this);preview.addView(row);
            for(char k:sample.toCharArray()){
                boolean enter=k=='↵';
                TextView tile=new TextView(this);
                tile.setTypeface(Typeface.DEFAULT_BOLD);tile.setText(String.valueOf(k));tile.setTextSize(20);tile.setGravity(Gravity.CENTER);
                if(k!='⇧' && !enter) tile.setTypeface(Control.letterFont(Control.LETTER_WEIGHT.read(prefs)));
                if(k!='⇧' && !enter) tile.setTextScaleX(Control.LETTER_WIDTH.read(prefs)/100f);
                int background=color(prefs,enter?3:k=='⇧'?SPECIAL_BACKGROUND:1);
                tile.setTextColor(color(prefs,enter?ENTER_ICON:2));
                tile.setBackgroundColor(background);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44)-gapY,enter?1.6f:1);
                lp.setMargins(gapX/2,gapY/2,gapX-gapX/2,gapY-gapY/2);row.addView(tile,lp);
            }
        }
        for(int i=0;i<fields.length;i++) fields[i].setText(FIELDS[i]+"   "+hex(i));
    }
    private void editColor(int index){
        EditText input=new EditText(this);input.setSingleLine();input.setText(hex(index));input.selectAll();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(FIELDS[index]).setView(input)
            .setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String raw=input.getText().toString().trim();
            if(!raw.matches("#?[0-9a-fA-F]{6}")){input.setError("Enter a color in the format #RRGGBB");return;}
            prefs.edit().putInt("color"+index,Color.parseColor(raw.startsWith("#")?raw:"#"+raw)).apply();
            updatePreview();dialog.dismiss();
        });
    }
}
