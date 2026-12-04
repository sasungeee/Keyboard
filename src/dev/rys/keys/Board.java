package dev.rys.keys;

import android.content.res.Configuration;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.graphics.drawable.Drawable;
import java.util.*;

final class Board extends View {
    final KeyboardService ime;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<float[]> trace=new ArrayList<>();
    private List<float[]> fadingTrace=Collections.emptyList();
    private final Path trailPath=new Path();
    private long traceStart;
    private int trailDuration;
    private List<Layout.Key> keys;
    private int language=-1,page=-2;
    private Layout.Key pressed,lastTap;
    private long tapHighlightUntil;
    private float downX,downY,lastCursor;
    private boolean sliding,cursor,repeated;
    private List<String> shownChoices=Collections.emptyList();
    private float suggestionScroll,scrollAtDown;
    private boolean scrollingSuggestions;
    private final int touchSlop;
    private static final int CLIPBOARD=3, SETTINGS=4, PASTE=5;
    private static final int[] ROW_LABEL_DP={23,26,26,26,20};
    private final Map<String,Drawable> icons=new HashMap<>();
    private Layout.HoldMenu menu;
    private String pasteId;
    private int option,toolbar=-1,clipRow=-1;
    private float letterWidth;
    private float suggestionHeight;
    private float keyGapY;
    private int letterWeight;
    private Typeface letterFont;
    private boolean letterSymbols;
    private final float dp;
    Board(KeyboardService ime) {
        super(ime);this.ime=ime;dp=getResources().getDisplayMetrics().density;
        touchSlop=ViewConfiguration.get(ime).getScaledTouchSlop();
        icons.put(Layout.LANG_KEY,ime.getDrawable(R.drawable.globe));
        icons.put(Layout.ENTER,ime.getDrawable(R.drawable.enter));
        icons.put(Layout.SHIFT,ime.getDrawable(R.drawable.shift));
        icons.put("⇪",ime.getDrawable(R.drawable.caps_lock));
        icons.put(Layout.DEL,ime.getDrawable(R.drawable.backspace));
        icons.put("▤",ime.getDrawable(R.drawable.clipboard));
        icons.put("⚙",ime.getDrawable(R.drawable.sliders));
        icons.put("×close",ime.getDrawable(R.drawable.close));
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        refresh();
    }
    void refresh() {
        suggestionHeight=Control.SUGGESTION_HEIGHT.read(ime.prefs)/100f;
        keyGapY=Control.GAP_Y.read(ime.prefs)*dp;
        trailDuration=Control.TRAIL_FADE.read(ime.prefs);
        letterWidth=Control.LETTER_WIDTH.read(ime.prefs)/100f;
        int weight=Control.LETTER_WEIGHT.read(ime.prefs);
        if(letterWeight!=weight) {letterWeight=weight;letterFont=Control.letterFont(weight);}
        letterSymbols=ime.prefs.getBoolean("letterSymbols",true);
        if(!shownChoices.equals(ime.choices)) suggestionScroll=0;
        shownChoices=ime.choices;
        if(language!=ime.lang || page!=ime.page) {
            language=ime.lang;page=ime.page;keys=Layout.keys(language,page);
        }
        invalidate();
    }
    @Override protected void onMeasure(int width,int height) {
        int screen=getResources().getDisplayMetrics().heightPixels;
        int wanted=Math.round(dp*(getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE?212:298)*Control.HEIGHT.read(ime.prefs)/100f);
        int total=Math.round(wanted*(5.1f+suggestionHeight)/6.1f);
        setMeasuredDimension(MeasureSpec.getSize(width),Math.min(total,screen*74/100));
    }
    private float unit(){return getWidth()/12f;}
    private float row(){return getHeight()/(5.1f+suggestionHeight);}
    private float top(){return row()*suggestionHeight;}
    private float heightOf(int keyRow){return keyRow==4?getHeight()-top()-4*row():row();}
    private int color(int i){return Settings.color(ime.prefs,i);}
    private void box(Canvas c,float l,float t,float r,float b,int color) {
        paint.setColor(color);paint.setStyle(Paint.Style.FILL);
        c.drawRoundRect(l,t,r,b,6*dp,6*dp,paint);
    }
    private void label(Canvas c,String text,float x,float y,float size,int color,float width) {
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(size);
        if(paint.measureText(text)>width) paint.setTextSize(size*width/paint.measureText(text));
        c.drawText(text,x,y-(paint.ascent()+paint.descent())/2,paint);
    }
    private void keyLabel(Canvas c,String value,float x,float y,float size,int foreground,float width) {
        paint.setTypeface(letterFont);
        paint.setTextScaleX(letterWidth);
        label(c,display(value),x,y,size,foreground,width);
        paint.setTextScaleX(1);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
    }
    private void face(Canvas c,Layout.Key key,float left,float y,float width,float height,float size,String hint) {
        String value=key.value;
        if(page<0 && language==0 && (value.equals(Layout.SHIFT) || value.equals(Layout.DEL))) {
            // Keep the full touch target across the extra gutter beside Z and M.
            if(value.equals(Layout.DEL)) left+=.12f*unit();
            width-=.12f*unit();
        }
        float gapX=Math.min(Control.GAP_X.read(ime.prefs)*dp/2f,width*.22f);
        float gapY=Math.min(keyGapY/2f,row()*.22f);
        boolean enter=value.equals(Layout.ENTER);
        int background=enter?color(3):Layout.specialKey(value)?color(Settings.SPECIAL_BACKGROUND):color(1);
        boolean highlighted=(key==pressed && !sliding) || (key==lastTap && SystemClock.uptimeMillis()<tapHighlightUntil);
        int foreground=color(enter?Settings.ENTER_ICON:2);
        if(highlighted) {
            background=Settings.darker(background);
            foreground=Settings.darker(foreground);
        }
        box(c,left+gapX,y+gapY,left+width-gapX,y+height-gapY,background);
        String caption=display(value);
        Drawable icon=icons.get(caption);
        float center=left+width/2, mid=y+height/2;
        if(icon==null) {
            keyLabel(c,value,center,mid,size,foreground,width-2*gapX-3*dp);
        } else icon(c,icon,center,mid,Math.min(29*dp,
            Math.min(width-2*gapX,height-2*gapY)-3*dp),foreground);
        if(value.equals(Layout.SHIFT) && ime.shift && !ime.capsLock) {
            float bottom=y+height-gapY-2*dp;
            box(c,center-5*dp,bottom-2*dp,center+5*dp,bottom,foreground);
        }
        if(!hint.isEmpty()) {
            paint.setColor(foreground);paint.setAlpha(195);paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(Math.min(11*dp,(height-2*gapY)*.24f));
            paint.setTextScaleX(letterWidth);
            paint.setTypeface(letterFont);
            c.drawText(hint,left+width-gapX-2*dp,y+gapY+dp-paint.ascent(),paint);
            paint.setTextScaleX(1);paint.setTypeface(Typeface.DEFAULT_BOLD);
        }
    }
    private void icon(Canvas c,Drawable icon,float x,float y,float size,int tint) {
        icon.setTint(tint);float r=size/2;
        icon.setBounds(Math.round(x-r),Math.round(y-r),Math.round(x+r),Math.round(y+r));
        icon.draw(c);
    }
    private float toolbarButton(){return Math.min(top(),48*dp);}
    private float suggestionGap(){return Math.max(2*dp,Control.GAP_X.read(ime.prefs)*dp);}
    private float suggestionTextSize(){return Math.min(22*dp,top()*.52f);}
    private float suggestionWidth(String word) {
        paint.setTextSize(suggestionTextSize());
        return Math.max((getWidth()-2*toolbarButton())/3f,paint.measureText(word)+12*dp+suggestionGap());
    }
    private float maxSuggestionScroll() {
        float total=0;
        for(String word:ime.choices) total+=suggestionWidth(word);
        return Math.max(0,total-(getWidth()-2*toolbarButton()));
    }
    private int barItem(float x) {
        float button=toolbarButton();
        if(x>=getWidth()-button) return CLIPBOARD;
        if(x<button) return SETTINGS;
        if(ime.showPaste()) return PASTE;
        float right=button-suggestionScroll;
        if(!ime.clipOpen) for(int i=0;i<ime.choices.size();i++) {
            right+=suggestionWidth(ime.choices.get(i));
            if(x<right) return i;
        }
        return -1;
    }
    private String display(String key) {
        if(key.equals(Layout.SPACE)) return cursor?"◀   ▶":Layout.SPACE_LABEL[language];
        if(key.equals("?123")) return "#1?";
        if(key.equals(Layout.SHIFT) && ime.capsLock) return "⇪";
        if(key.equals(Layout.PAGE)) return (page+1)+"/"+Layout.SYMBOLS.length;
        return ime.shift && page<0?key.toUpperCase(Locale.ROOT):key;
    }
    @Override protected void onDraw(Canvas c) {
        c.drawColor(color(0));
        float w=getWidth();
        float button=toolbarButton();
        float iconSize=Math.min(top()*.62f,24*dp);
        if(toolbar==SETTINGS || toolbar==CLIPBOARD) {
            float left=toolbar==SETTINGS?0:w-button;
            box(c,left,0,left+button,top(),Settings.darker(color(0)));
        }
        icon(c,icons.get("⚙"),button/2,top()/2,iconSize,color(2));
        icon(c,icons.get(ime.clipOpen?"×close":"▤"),w-button/2,top()/2,iconSize,color(2));
        if(ime.showPaste()) {
            float gap=suggestionGap()/2, gapY=Math.min(keyGapY/2f,top()*.22f);
            int background=color(Settings.SPECIAL_BACKGROUND);
            box(c,button+gap,gapY,w-button-gap,top()-gapY,toolbar==PASTE?Settings.darker(background):background);
            paint.setTextSize(suggestionTextSize());
            String preview=ime.clipPreview();
            float width=Math.max(1,w-2*(button+gap+4*dp));
            int count=paint.breakText(preview,true,Math.max(1,width-paint.measureText("…")),null);
            if(count<preview.length()) preview=preview.substring(0,count)+"…";
            label(c,preview,w/2,top()/2,suggestionTextSize(),color(2),width);
        } else if(!ime.clipOpen) {
            suggestionScroll=Math.min(suggestionScroll,maxSuggestionScroll());
            float left=button-suggestionScroll;
            float gapX=suggestionGap()/2f, gapY=Math.min(keyGapY/2f,top()*.22f);
            int background=color(Settings.SPECIAL_BACKGROUND);
            c.save();c.clipRect(button,0,w-button,top());
            for(int i=0;i<ime.choices.size();i++) {
                String word=ime.choices.get(i);
                float width=suggestionWidth(word);
                box(c,left+gapX,gapY,left+width-gapX,top()-gapY,toolbar==i?Settings.darker(background):background);
                label(c,word,left+width/2,top()/2,suggestionTextSize(),color(2),width-2*gapX);
                left+=width;
            }
            c.restore();
        }
        if(ime.clipOpen) {
            label(c,"Clipboard",w/2,top()/2,17*dp,color(2),w-2*button);
            if(ime.clips.isEmpty()) label(c,"Clipboard is empty",w/2,top()+row(),18*dp,color(2),w);
            for(int i=0;i<ime.clips.size();i++) {
                float y=top()+i*row();
                box(c,4*dp,y+2*dp,getWidth()-4*dp,y+row()-2*dp,clipRow==i?Settings.darker(color(1)):color(1));
                String s=ime.clips.get(i).replace('\n',' ');
                if(s.length()>52) s=s.substring(0,51)+"…";
                label(c,s,getWidth()/2f,y+row()/2,17*dp,color(2),getWidth()-22*dp);
            }
            return;
        }
        for(Layout.Key k:keys) {
            float left=k.left*unit(),right=k.right*unit(),y=top()+k.row*row();
            float size=k.value.equals(Layout.SPACE)?16:ROW_LABEL_DP[k.row];
            face(c,k,left,y,right-left,heightOf(k.row),Math.min(size*dp,row()*.56f),
                page<0?Layout.hint(k.value,language,letterSymbols):"");
        }
        if(cursor) {
            c.drawColor(0x66000000);
        } else if(sliding || !fadingTrace.isEmpty()) {
            drawTrail(c,sliding?trace:fadingTrace);
        } else if(pressed!=null && !pressed.value.equals(Layout.SPACE) && !Layout.specialKey(pressed.value)) {
            int count=menu==null?1:menu.options.length();
            float width=cell(), left=(menu==null?pressed.left:menu.left)*unit();
            float bottom=top()+pressed.row*row(), y=Math.max(0,bottom-heightOf(pressed.row));
            int background=menu==null?color(1):color(Settings.SPECIAL_BACKGROUND);
            box(c,left,y,left+count*width,bottom,background);
            for(int i=0;i<count;i++) {
                String value=menu==null?pressed.value:menu.options.substring(i,i+1);
                float x=left+i*width;
                if(menu!=null && i==option) box(c,x,y,x+width,bottom,color(1));
                keyLabel(c,value,x+width/2,(bottom+y)/2,Math.min(26*dp,(bottom-y)*.56f),color(2),width-3*dp);
            }
        }
    }
    private void drawTrail(Canvas canvas,List<float[]> points) {
        float elapsed=SystemClock.uptimeMillis()-traceStart;
        float cutoff=elapsed-trailDuration;
        int last=points.size()-1;
        if(last<1 || points.get(last)[2]<=cutoff) {
            fadingTrace=Collections.emptyList();
            return;
        }
        int first=last-1;
        while(first>0 && points.get(first)[2]>cutoff) first--;
        float[] start=points.get(first),next=points.get(first+1);
        float fraction=start[2]<cutoff?(cutoff-start[2])/(next[2]-start[2]):0;
        float ux=unit(),ry=row(),offset=top();
        trailPath.rewind();
        trailPath.moveTo((start[0]+fraction*(next[0]-start[0]))*ux,
            offset+(start[1]+fraction*(next[1]-start[1]))*ry);
        for(int i=first+1;i<last;i++) {
            float[] point=points.get(i),after=points.get(i+1);
            trailPath.quadTo(point[0]*ux,offset+point[1]*ry,
                (point[0]+after[0])*ux/2,offset+(point[1]+after[1])*ry/2);
        }
        float[] end=points.get(last);
        trailPath.lineTo(end[0]*ux,offset+end[1]*ry);
        paint.setColor(color(3));
        paint.setAlpha(Math.min(255,Math.round(255*(end[2]-cutoff)/trailDuration)));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Control.TRAIL.read(ime.prefs)*dp);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(trailPath,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        postInvalidateOnAnimation();
    }
    private float cell(){return (pressed.right-pressed.left)*unit();}
    private void select(float x,float y){
        float left=menu.left*unit(),keyTop=top()+pressed.row*row();
        if(Math.hypot(x-downX,y-downY)<=touchSlop
            || (y>=keyTop && y<keyTop+heightOf(pressed.row) && x>=pressed.left*unit() && x<pressed.right*unit())) {
            option=menu.primary;
            return;
        }
        option=(x<left || x>=left+menu.options.length()*cell() || y<keyTop-heightOf(pressed.row) || y>keyTop+heightOf(pressed.row))
            ? -1 : (int)((x-left)/cell());
    }
    private final Runnable hold=new Runnable(){
        @Override public void run(){
            if(pressed==null || sliding) return;
            if(pressed.value.equals(Layout.SPACE)) {cursor=true;ime.vibrateKey();}
            else if(pressed.value.equals(Layout.DEL)) {ime.tap(Layout.DEL);repeated=true;postDelayed(this,Control.REPEAT.read(ime.prefs));}
            else {
                String choices=Layout.alternatives(pressed.value,language,letterSymbols);
                if(!choices.isEmpty()) {
                    menu=new Layout.HoldMenu(pressed,choices);
                    option=menu.primary;ime.vibrateKey();
                }
            }
            invalidate();
        }
    };
    private void clear(){
        removeCallbacks(hold);pressed=null;trace.clear();fadingTrace=Collections.emptyList();menu=null;sliding=false;cursor=false;repeated=false;scrollingSuggestions=false;toolbar=-1;clipRow=-1;invalidate();
    }
    @Override protected void onDetachedFromWindow(){clear();super.onDetachedFromWindow();}
    private void point(float x,float y,long time) {
        float px=x/unit(),py=(y-top())/row();
        if(!trace.isEmpty()){
            float[] prev=trace.get(trace.size()-1);
            if(Math.hypot(prev[0]-px,prev[1]-py)<.08) return;
        }
        trace.add(new float[]{px,py,time-traceStart});
    }
    private void motion(float x,float y,long time) {
        if(toolbar>=0 && toolbar<CLIPBOARD && maxSuggestionScroll()>0) {
            if(Math.abs(x-downX)>touchSlop) scrollingSuggestions=true;
            if(scrollingSuggestions) suggestionScroll=Math.max(0,Math.min(maxSuggestionScroll(),scrollAtDown+downX-x));
        }
        if(pressed==null) return;
        if(menu!=null) select(x,y);
        else if(cursor) {
            float step=13*dp;
            while(Math.abs(x-lastCursor)>=step) {
                int dir=x>lastCursor?1:-1;ime.move(dir);lastCursor+=dir*step;
            }
        } else if(!pressed.value.equals(Layout.SPACE)){
            if(Math.hypot(x-downX,y-downY)>.54f*unit()) {
                removeCallbacks(hold);
            }
            if(!sliding && ime.canSwipe() && pressed.isLetter() && Math.hypot(x-downX,y-downY)>touchSlop)
                sliding=Layout.startsSwipe(pressed,keyAt(x,y),(x-downX)/unit(),(y-downY)/row());
            point(x,y,time);
        } else lastCursor=x;
    }
    private int pointer=-1;
    private Layout.Key keyAt(float x,float y) {
        return Layout.hit(keys,x/unit(),(y-top())/row(),Math.min(.44f,keyGapY/row()));
    }
    private void begin(float x,float y,long time) {
        clear();traceStart=time;lastTap=null;downX=x;downY=y;lastCursor=x;scrollAtDown=suggestionScroll;
        if(y<top()) {toolbar=barItem(x);if(toolbar==PASTE) pasteId=ime.pasteId();}
        else if(ime.clipOpen) clipRow=(int)((y-top())/row());
        else {
            pressed=keyAt(x,y);
            if(pressed!=null) {point(x,y,time);postDelayed(hold,Control.HOLD.read(ime.prefs));ime.vibrateKey();}
        }
    }
    private void release(float x,float y,long time) {
        motion(x,y,time);removeCallbacks(hold);
        if(toolbar>=0 && !scrollingSuggestions && y<top() && barItem(x)==toolbar) {
            if(toolbar==CLIPBOARD) ime.clipboard();
            else if(toolbar==SETTINGS) ime.settings();
            else if(toolbar==PASTE) ime.pasteCurrent(pasteId);
            else ime.choose(toolbar);
        } else if(clipRow>=0 && y>=top() && clipRow==(int)((y-top())/row())) ime.paste(clipRow);
        else if(pressed!=null && !cursor && !repeated) {
            if(menu!=null) {
                if(option>=0) ime.tap(menu.options.substring(option,option+1));
            } else if(sliding) ime.swipe(trace);
            else {
                lastTap=pressed;tapHighlightUntil=SystemClock.uptimeMillis()+64;
                postInvalidateDelayed(65);
                ime.tap(pressed.value);
            }
        }
        List<float[]> released=Collections.emptyList();
        if(sliding) {released=trace;trace=new ArrayList<>();}
        clear();fadingTrace=released;
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int index=e.getActionIndex();
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_POINTER_DOWN:
                int previous=e.findPointerIndex(pointer);
                if(previous>=0) release(e.getX(previous),e.getY(previous),e.getEventTime());
                // The newer finger takes over so that overlapping thumb taps retain their order.
            case MotionEvent.ACTION_DOWN:
                pointer=e.getPointerId(index);
                begin(e.getX(index),e.getY(index),e.getEventTime());break;
            case MotionEvent.ACTION_MOVE:
                int active=e.findPointerIndex(pointer);
                if(active<0) break;
                for(int i=0;i<e.getHistorySize();i++) motion(e.getHistoricalX(active,i),e.getHistoricalY(active,i),e.getHistoricalEventTime(i));
                motion(e.getX(active),e.getY(active),e.getEventTime());break;
            case MotionEvent.ACTION_POINTER_UP:case MotionEvent.ACTION_UP:
                if(e.getPointerId(index)==pointer) {
                    release(e.getX(index),e.getY(index),e.getEventTime());pointer=-1;
                }
                break;
            case MotionEvent.ACTION_CANCEL:clear();pointer=-1;break;
        }
        invalidate();return true;
    }
}
