package dev.rys.keys;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.util.*;
import java.util.concurrent.*;

public class KeyboardService extends InputMethodService {
    private final Lexicon[] books=new Lexicon[3];
    private final boolean[] loading=new boolean[Layout.LANG.length];
    private final ExecutorService loader=Executors.newSingleThreadExecutor();
    private ClipboardManager clipboardManager;
    private final ClipboardManager.OnPrimaryClipChangedListener clipChanged=()->readClipboard(true);
    private boolean watchingClipboard,sensitiveClip;
    private String currentClip="",clipId="",consumedClip="";
    final List<String> clips=new ArrayList<>();
    List<String> choices=Collections.emptyList();
    Board board;
    int lang,page=-1;
    boolean shift,capsLock,clipOpen;
    private boolean capsField,manualShift;
    private long lastShiftTap=-1;
    private boolean swipeField,predict,gestureWord,swipeComposing,allowPersonal;
    private String composing="";
    private SwipeUndo undo;
    private boolean wholeWordDelete() {return prefs.getBoolean("deleteSwipeWord",false);}
    private ExtractedText selection(InputConnection ic) {
        ExtractedTextRequest request=new ExtractedTextRequest();
        request.hintMaxChars=1;
        request.hintMaxLines=1;
        return ic.getExtractedText(request,0);
    }
    private int insertionStart(InputConnection ic) {
        ExtractedText text=selection(ic);
        if(text==null || text.selectionStart<0 || text.selectionEnd<0) return -1;
        return text.startOffset+Math.min(text.selectionStart,text.selectionEnd);
    }
    private boolean eraseSwipe(InputConnection ic) {
        ExtractedText text=selection(ic);
        if(text!=null && text.selectionStart>=0 && text.selectionEnd>=0) {
            if(!undo.atCursor(text.startOffset+text.selectionStart,text.startOffset+text.selectionEnd)) return false;
        } else {
            CharSequence selected=ic.getSelectedText(0);
            if(selected!=null && selected.length()>0) return false;
        }
        CharSequence before=ic.getTextBeforeCursor(undo.word.length(),0);
        if(!undo.matches(before)) {
            // Editors can withhold surrounding text while still supporting composition.
            return before==null && swipeComposing && ic.commitText("",1);
        }
        ic.finishComposingText();
        return ic.deleteSurroundingText(undo.word.length(),0);
    }
    private SwipePath originalSwipe,erasedSwipe;
    private String correctionContext;
    private final SwipeCorrections[] corrections=new SwipeCorrections[Layout.LANG.length];
    private boolean typingLiteral;
    SharedPreferences prefs;

    private SwipeCorrections corrections() {
        if(corrections[lang]==null) corrections[lang]=new SwipeCorrections(prefs.getString("corrections_"+Layout.LANG[lang],""));
        return corrections[lang];
    }
    private void clearCorrection() {originalSwipe=null;erasedSwipe=null;correctionContext=null;}
    private String cursorContext(InputConnection ic) {
        CharSequence before=ic.getTextBeforeCursor(16,0),after=ic.getTextAfterCursor(16,0);
        return before==null || after==null?null:before.toString()+"\u0000"+after;
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceChanged=(settings,key)-> {
        if("languages".equals(key) && (settings.getInt("languages",1) & (1<<lang))==0) {
            acceptWord();
            validateLanguage();
            page=-1;resetShift();
        }
        if("languages".equals(key) || "language".equals(key)) loadDictionaries();
        if("autoCaps".equals(key) || "languages".equals(key)) updateShift();
        if(board!=null && (Control.HEIGHT.name().equals(key) || Control.SUGGESTION_HEIGHT.name().equals(key))) board.requestLayout();
        if("color0".equals(key)) updateNavigationBar();
        if("deleteSwipeWord".equals(key)) undo=null;
        if("learn".equals(key)) clearCorrection();
        if("learn".equals(key) && !gestureWord) suggest();
        else refresh();
    };

    @Override public void onCreate() {
        super.onCreate();
        prefs=getSharedPreferences("keys",MODE_PRIVATE);
        lang=prefs.getInt("language",0);
        validateLanguage();
        clipboardManager=getSystemService(ClipboardManager.class);
        consumedClip=prefs.getString("consumedClip","");
        prefs.registerOnSharedPreferenceChangeListener(preferenceChanged);
        loadDictionaries();
    }
    private boolean needsDictionary(int index) {
        // Leave space for the IME window on devices with a small app heap.
        if(Runtime.getRuntime().maxMemory()<96L*1024*1024) return index==lang;
        return (prefs.getInt("languages",1) & (1<<index))!=0;
    }
    private void loadDictionaries() {
        Handler main=new Handler(Looper.getMainLooper());
        for(int i=0;i<books.length;i++) {
            final int index=(lang+i)%books.length;
            if(!needsDictionary(index)) {books[index]=null;continue;}
            if(loading[index] || books[index]!=null) continue;
            loading[index]=true;
            loader.execute(()->{
                try {
                    Lexicon book;
                    try(AssetFileDescriptor asset=getAssets().openFd(Layout.LANG[index]+".kdx");
                        FileInputStream input=new FileInputStream(asset.getFileDescriptor())) {
                        book=new Lexicon(index,input.getChannel().map(FileChannel.MapMode.READ_ONLY,
                            asset.getStartOffset(),asset.getLength()));
                    }
                    for(Map.Entry<String,?> item:history(index).getAll().entrySet())
                        book.setUses(item.getKey(),(Integer)item.getValue());
                    main.post(()->{
                        loading[index]=false;
                        if(loader.isShutdown() || !needsDictionary(index)) return;
                        books[index]=book;
                        if(lang==index && !gestureWord) suggest();
                    });
                } catch(IOException e) {
                    android.util.Log.e("keyboard","Dictionary unavailable",e);
                    main.post(()->loading[index]=false);
                }
            });
        }
    }
    private SharedPreferences history(int language) {
        return getSharedPreferences("words_"+Layout.LANG[language],MODE_PRIVATE);
    }
    private boolean personal() {return allowPersonal && prefs.getBoolean("learn",true);}
    private void validateLanguage() {
        int mask=prefs.getInt("languages",1);
        if((mask & (1<<lang))==0) lang=Layout.nextEnabled(lang,mask);
    }
    @Override public void onStartInputView(EditorInfo info,boolean restarting) {
        super.onStartInputView(info,restarting);
        updateNavigationBar();
        if(!watchingClipboard && clipboardManager!=null) {
            clipboardManager.addPrimaryClipChangedListener(clipChanged);
            watchingClipboard=true;
        }
        readClipboard(false);
        validateLanguage();
        updateShift();
        if(board!=null) {board.requestLayout();refresh();}
    }
    private void updateNavigationBar() {
        Window window=getWindow().getWindow();
        int background=Settings.color(prefs,0);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setNavigationBarColor(background);
        if(Build.VERSION.SDK_INT>=28) window.setNavigationBarDividerColor(background);
        if(Build.VERSION.SDK_INT>=29) window.setNavigationBarContrastEnforced(false);
        if(Build.VERSION.SDK_INT>=26) {
            View decor=window.getDecorView();
            int flags=decor.getSystemUiVisibility();
            int light=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(android.graphics.Color.luminance(background)>.179f?flags|light:flags&~light);
        }
    }
    @Override public void onDestroy() {stopClipboard();prefs.unregisterOnSharedPreferenceChangeListener(preferenceChanged);loader.shutdownNow();super.onDestroy();}
    @Override public View onCreateInputView() {board=new Board(this);return board;}
    @Override public boolean onEvaluateFullscreenMode() {return false;}
    @Override public void onStartInput(EditorInfo info,boolean restarting) {
        super.onStartInput(info,restarting);
        int type=info.inputType & InputType.TYPE_MASK_CLASS, variation=info.inputType & InputType.TYPE_MASK_VARIATION;
        swipeField=type==InputType.TYPE_CLASS_TEXT && variation!=InputType.TYPE_TEXT_VARIATION_PASSWORD
            && variation!=InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD && variation!=InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            && variation!=InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS && variation!=InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
        capsField=swipeField && variation!=InputType.TYPE_TEXT_VARIATION_URI;
        predict=capsField && (info.inputType & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0;
        allowPersonal=predict && (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)==0;
        if(restarting && getCurrentInputConnection()!=null) getCurrentInputConnection().finishComposingText();
        SwipeUndo previous=undo;
        reset();
        if(restarting && swipeField && previous!=null && previous.end>=0
            && previous.atCursor(info.initialSelStart,info.initialSelEnd)) undo=previous;
        boolean numericLayout=type==InputType.TYPE_CLASS_NUMBER || type==InputType.TYPE_CLASS_PHONE || type==InputType.TYPE_CLASS_DATETIME;
        page=numericLayout?0:-1;typingLiteral=false;
        clipOpen=false;resetShift();updateShift();
        refresh();
    }
    @Override public void onFinishInputView(boolean finishing) {
        acceptWord();clipOpen=false;stopClipboard();super.onFinishInputView(finishing);
    }
    @Override public void onUpdateSelection(int os,int oe,int ns,int ne,int cs,int ce) {
        super.onUpdateSelection(os,oe,ns,ne,cs,ce);
        if(undo!=null && !undo.atCursor(ns,ne)) {
            finishWord();
        } else {
            if(undo!=null) undo.end=ne;
            if(!composing.isEmpty() && (ns!=ne || (ce>=0 && ne!=ce) || (ce<0 && (ns!=os || undo!=null)))) {
                // The editor may have committed our composing span as plain text.
                SwipeUndo inserted=undo;
                SwipePath trace=originalSwipe;
                finishWord();
                undo=inserted;
                if(undo!=null) originalSwipe=trace;
            }
        }
        if(ns!=os || ne!=oe) {updateShift();refresh();}
    }
    void refresh() {if(board!=null) board.refresh();}
    private void reset() {undo=null;clearCorrection();composing="";gestureWord=false;swipeComposing=false;choices=Collections.emptyList();}
    private void finishWord() {
        InputConnection ic=getCurrentInputConnection();
        if(!composing.isEmpty() && ic!=null) ic.finishComposingText();
        reset();refresh();
    }
    private void acceptWord() {
        if(personal() && composing.length()>=2 && composing.length()<=40 && books[lang]!=null) {
            String word=composing.toLowerCase(Locale.ROOT).replace('’',(char)39);
            SharedPreferences store=history(lang);
            int count=store.getInt(word,0);
            if(books[lang].setUses(word,Math.min(10000,count+1))) {
                if(erasedSwipe!=null && !gestureWord) {
                    corrections().remember(erasedSwipe.points,word);
                    prefs.edit().putString("corrections_"+Layout.LANG[lang],corrections().save()).apply();
                }
                SharedPreferences.Editor edit=store.edit();
                if(count==0) {
                    Map<String,?> saved=store.getAll();
                    if(saved.size()>=2000) {
                        String least=Collections.min(saved.keySet(),Comparator.comparingInt(w->(Integer)saved.get(w)));
                        books[lang].forget(least);edit.remove(least);
                    }
                }
                edit.putInt(word,Math.min(10000,count+1)).apply();
            }
        }
        finishWord();
    }
    void suggest() {
        choices=books[lang]==null || composing.isEmpty()?Collections.emptyList():books[lang].prefix(composing.toLowerCase(Locale.ROOT).replace('’', (char)39),personal());
        if(!composing.isEmpty() && Character.isUpperCase(composing.charAt(0))) choices=capitalized(choices);
        refresh();
    }
    private List<String> capitalized(List<String> words) {
        List<String> result=new ArrayList<>();
        for(String w:words) result.add(capsLock?w.toUpperCase(Locale.ROOT):w.substring(0,1).toUpperCase(Locale.ROOT)+w.substring(1));
        return result;
    }
    void choose(int index) {
        if(index>=choices.size()) return;
        InputConnection ic=getCurrentInputConnection();
        if(ic==null) return;
        String choice=choices.get(index);
        if(!ic.setComposingText(choice,1)) return;
        if(undo!=null) undo=new SwipeUndo(choice,undo.end<0?-1:undo.end-undo.word.length());
        composing=choices.get(index);gestureWord=true;choices=Collections.emptyList();updateShift();refresh();
    }
    void swipe(List<float[]> trace) {
        if(!canSwipe()) return;
        InputConnection ic=getCurrentInputConnection();
        if(trace.size()<2 || ic==null) return;
        SwipePath path=new SwipePath(trace);
        ic.beginBatchEdit();
        try {
            acceptWord();
            List<String> matches=books[lang].swipe(path,personal());
            if(personal()) corrections().suggest(path,matches);
            if(matches.isEmpty()) return;
            originalSwipe=personal()?path:null;
            CharSequence last=ic.getTextBeforeCursor(1,0);
            boolean space=last!=null && last.length()>0 && Character.isLetterOrDigit(last.charAt(0));
            boolean capitalize=shift || (!manualShift && autoCaps()==Capitalization.WORDS);
            int start=wholeWordDelete()?insertionStart(ic):-1;
            if(space && start>=0) start++;
            if(!predict) {
                // A URL bar may supply inline completion. Replace its selection in one edit.
                String word=capitalize?capitalized(matches).get(0):matches.get(0);
                if(ic.commitText(space?" "+word:word,1) && wholeWordDelete()) undo=new SwipeUndo(word,start);
                typingLiteral=true;manualShift=false;lastShiftTap=-1;updateShift();refresh();
                return;
            }
            if(space) ic.commitText(" ",1);
            choices=capitalize?capitalized(matches):matches;
            composing=choices.get(0);gestureWord=true;swipeComposing=true;
            manualShift=false;lastShiftTap=-1;updateShift();
            if(ic.setComposingText(composing,1)) {
                if(wholeWordDelete()) undo=new SwipeUndo(composing,start);
            } else reset();
        } finally {ic.endBatchEdit();}
        refresh();
    }
    boolean canSwipe() {return swipeField && books[lang]!=null && page==-1;}
    void move(int direction) {
        finishWord();
        manualShift=false;
        sendDownUpKeyEvents(direction<0?KeyEvent.KEYCODE_DPAD_LEFT:KeyEvent.KEYCODE_DPAD_RIGHT);
    }
    private void resetShift() {
        shift=false;
        manualShift=false;
        capsLock=false;
        lastShiftTap=-1;
    }
    private int autoCaps() {
        return capsField && page<0?prefs.getInt("autoCaps",Capitalization.OFF):Capitalization.OFF;
    }
    private void updateShift() {
        if(capsLock || manualShift) return;
        int mode=autoCaps();
        if(mode==Capitalization.OFF || !composing.isEmpty()) {
            shift=mode==Capitalization.WORDS && gestureWord;
            return;
        }
        InputConnection ic=getCurrentInputConnection();
        shift=ic!=null && Capitalization.atBoundary(mode,ic.getTextBeforeCursor(128,0));
    }
    private void tapShift() {
        long now=SystemClock.uptimeMillis();
        if(capsLock) resetShift();
        else if(lastShiftTap>=0 && now-lastShiftTap<=ViewConfiguration.getDoubleTapTimeout()) {
            shift=true;capsLock=true;
            lastShiftTap=-1;
        } else {
            shift=!shift;
            lastShiftTap=now;
        }
        manualShift=true;
    }
    void tap(String key) {
        InputConnection ic=getCurrentInputConnection();
        if(ic==null) return;
        if(!key.equals(Layout.SHIFT)) lastShiftTap=-1;
        switch(key) {
            case Layout.SHIFT: tapShift();break;
            case Layout.LANG_KEY:
                acceptWord();lang=Layout.nextEnabled(lang,prefs.getInt("languages",1));page=-1;resetShift();prefs.edit().putInt("language",lang).apply();break;
            case "?123":acceptWord();page=0;break;
            case "ABC":page=-1;break;
            case Layout.PAGE:page=(page+1)%Layout.SYMBOLS.length;break;
            case Layout.DEL:
                SwipePath deleting=originalSwipe;
                if(undo!=null && wholeWordDelete()) {
                    ic.beginBatchEdit();
                    try {
                        boolean removed=eraseSwipe(ic);
                        if(removed) reset();
                        else {
                            finishWord();
                            deleting=null;
                            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                        }
                    } finally {ic.endBatchEdit();}
                    typingLiteral=false;
                } else if(!composing.isEmpty()) {
                    undo=null;swipeComposing=false;
                    composing=composing.substring(0,composing.offsetByCodePoints(composing.length(),-1));
                    ic.setComposingText(composing,1);
                    if(composing.isEmpty()) ic.finishComposingText();
                    gestureWord=false;suggest();
                } else {
                    clearCorrection();
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                    typingLiteral=false;
                }
                if(composing.isEmpty() && deleting!=null) {
                    originalSwipe=null;erasedSwipe=deleting;correctionContext=cursorContext(ic);
                }
                break;
            case Layout.ENTER:typingLiteral=false;acceptWord();if(!sendDefaultEditorAction(true)) sendKeyChar('\n');break;
            default:
                undo=null;
                String text=shift?key.toUpperCase(Locale.ROOT):key;
                if(predict && (Character.isLetter(text.charAt(0)) || (("'".equals(text)||"’".equals(text)) && !composing.isEmpty()))) {
                    if(gestureWord) {acceptWord();ic.commitText(" ",1);}
                    if(erasedSwipe!=null && composing.isEmpty() && (correctionContext==null || !correctionContext.equals(cursorContext(ic))))
                        clearCorrection();
                    originalSwipe=null;
                    composing+=text;ic.setComposingText(composing,1);suggest();
                } else {
                    acceptWord();ic.commitText(text,1);
                    typingLiteral=Character.isLetterOrDigit(text.charAt(0)) || (!predict && !Character.isWhitespace(text.charAt(0)));
                    if(Layout.SPACE.equals(key)) page=-1;
                }
                if(Character.isLetter(text.charAt(0))) manualShift=false;
        }
        updateShift();refresh();
    }
    private void stopClipboard() {
        if(watchingClipboard) clipboardManager.removePrimaryClipChangedListener(clipChanged);
        watchingClipboard=false;currentClip="";clipId="";
    }
    private void readClipboard(boolean changed) {
        if(!watchingClipboard) return;
        ClipData data=null;
        try {data=clipboardManager.getPrimaryClip();}
        catch(SecurityException ignored) { /* Some editors restrict clipboard access. */ }
        CharSequence item=data==null || data.getItemCount()==0?null:data.getItemAt(0).getText();
        currentClip=item==null?"":item.toString();
        clipId="";sensitiveClip=false;
        if(!currentClip.isEmpty()) {
            ClipDescription description=data.getDescription();
            sensitiveClip=description.getExtras()!=null && description.getExtras().getBoolean("android.content.extra.IS_SENSITIVE");
            long time=Build.VERSION.SDK_INT>=26?description.getTimestamp():0;
            if(time>0) clipId="t"+time;
            else {
                // Android 7 has no clip timestamp. Keep only a digest across sessions.
                clipId=digest(currentClip);
                if(changed && clipId.equals(consumedClip)) markConsumed("");
            }
        }
        refresh();
    }
    private static String digest(String value) {
        try {
            byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP);
        } catch(java.security.NoSuchAlgorithmException impossible) {throw new AssertionError(impossible);}
    }
    private void markConsumed(String id) {
        consumedClip=id;prefs.edit().putString("consumedClip",id).apply();
    }
    boolean showPaste() {
        return !clipOpen && composing.isEmpty() && !typingLiteral && !currentClip.isEmpty() && !clipId.equals(consumedClip);
    }
    String pasteId() {return clipId;}
    String clipPreview() {
        if(sensitiveClip) return "••••••";
        int n=Math.min(100,currentClip.length());
        return currentClip.substring(0,n).replace('\n',' ').replace('\r',' ').replace('\t',' ')+(n<currentClip.length()?"…":"");
    }
    void clipboard() {
        finishWord();clipOpen=!clipOpen;
        if(clipOpen) {
            readClipboard(false);
            if(!currentClip.isEmpty()) {
                clips.remove(currentClip);clips.add(0,currentClip);
                if(clips.size()>5) clips.remove(5);
            }
        }
        refresh();
    }
    void pasteCurrent(String expectedId) {
        readClipboard(false);
        if(showPaste() && clipId.equals(expectedId)) pasteText(currentClip);
    }
    void paste(int index) {
        if(index<0 || index>=clips.size()) return;
        readClipboard(false);
        pasteText(clips.get(index));
    }
    private void pasteText(String text) {
        InputConnection ic=getCurrentInputConnection();
        if(ic==null || !ic.commitText(text,1)) return;
        if(text.equals(currentClip)) markConsumed(clipId);
        reset();typingLiteral=false;clipOpen=false;manualShift=false;updateShift();refresh();
    }
    void settings() {
        startActivity(new Intent(this,Settings.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    void vibrateKey() {
        if(!prefs.getBoolean("haptic",true)) return;
        Vibrator v;
        if(Build.VERSION.SDK_INT>=31) {
            VibratorManager manager=getSystemService(VibratorManager.class);
            v=manager==null?null:manager.getDefaultVibrator();
        } else v=(Vibrator)getSystemService(VIBRATOR_SERVICE);
        if(v==null || !v.hasVibrator()) {
            if(board!=null) board.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            return;
        }
        if(Build.VERSION.SDK_INT>=33) {
            v.vibrate(VibrationEffect.createOneShot(28,VibrationEffect.DEFAULT_AMPLITUDE),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH));
        } else {
            android.media.AudioAttributes attributes=new android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build();
            if(Build.VERSION.SDK_INT>=26)
                v.vibrate(VibrationEffect.createOneShot(28,VibrationEffect.DEFAULT_AMPLITUDE),attributes);
            else v.vibrate(28,attributes);
        }
    }
}
