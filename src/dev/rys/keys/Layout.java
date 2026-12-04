package dev.rys.keys;

import java.util.*;

final class Layout {
    static final String[] LANG = {"en","ru","uk"};
    static final String[] LABEL = {"English","Russian","Ukrainian"};
    static final String[] SPACE_LABEL = {"English","Русский","Українська"};
    static final String SHIFT="⇧", DEL="⌫", LANG_KEY="◎", ENTER="↵", SPACE=" ", PAGE="⇄";
    static final String[][] LETTERS = {
        {"qwertyuiop","asdfghjkl","zxcvbnm"},
        {"йцукенгшщзх","фывапролджэ","ячсмитьбю"},
        {"йцукенгшщзх","фівапролджє","ячсмитьбю"}
    };
    // In the same order as the home and bottom letter rows. A space leaves a corner blank.
    private static final String[] HOME_HINTS={"@#$%&-+()","@#₽%&-+()/~","@#$%&-+()/~"};
    private static final String[] LOWER_HINTS={"*\"':;!?","*\"':;!ъ?-","*\"':;! ?-"};
    static final String[][] SYMBOLS = {
        {"\\<>~`{}[]=","&#$%_-+()/","@*\"':;!?"},
        {"€£¥₴₽¢₹₿₩₪","«»„“”‘’…•№","©®™°§¶†‡"},
        {"±×÷≠≈≤≥∞√π","∑∆∫µΩ∂∏∈∩∪","²³¹¼½¾‰∝"},
        {"←↑→↓↔↕⇒⇔↗↘","★☆♥♡♦♣♠♪♫✓","✔✕✦●○■□▲△"},
        {"¡¿ªº‹›·‒–—","ɑæœßðþçñåø","₀₁₂₃₄₅₆₇₈₉"}
    };
    static final class Key {
        final String value;
        final float left,right;
        final int row;
        Key(String value,float left,float right,int row) {
            this.value=value; this.left=left; this.right=right; this.row=row;
        }
        float x() { return (left+right)/2; }
        boolean isLetter() { return value.length()==1 && Character.isLetter(value.charAt(0)); }
    }
    static List<Key> keys(int language,int page) {
        List<Key> keys=new ArrayList<>();
        String[] rows=page<0 ? LETTERS[language] : SYMBOLS[page];
        row(keys,"1234567890",0,0,12);
        row(keys,rows[0],1,0,12);
        float middleInset=page<0 && language==0?.6f:0;
        row(keys,rows[1],2,middleInset,12-middleInset);
        float side=page<0 && language==0?1.8f:1.32f;
        row(keys,rows[2],3,side,12-side);
        keys.add(new Key(page<0?SHIFT:PAGE,0,side,3));
        keys.add(new Key(DEL,12-side,12,3));
        String[] bottom={page<0?"?123":"ABC",LANG_KEY,",",SPACE,".",ENTER};
        float[] edges={0,1.56f,2.88f,3.96f,9f,10.08f,12};
        for(int i=0;i<bottom.length;i++) keys.add(new Key(bottom[i],edges[i],edges[i+1],4));
        return keys;
    }
    private static void row(List<Key> keys,String chars,int row,float left,float right) {
        float w=(right-left)/chars.length();
        for(int i=0;i<chars.length();i++) keys.add(new Key(chars.substring(i,i+1),left+i*w,left+(i+1)*w,row));
    }
    // Coordinates use layout units horizontally and row heights vertically.
    static Key hit(List<Key> keys,float x,float y,float verticalGap) {
        if(x<0 || x>=12 || y<0 || y>=5.1f) return null;
        int row=Math.min(4,(int)y);
        Key nearest=null;
        float distance=Float.MAX_VALUE;
        for(Key k:keys) if(k.row==row) {
            float dx=Math.max(0,Math.max(k.left-x,x-k.right));
            if(dx<distance || x==k.left) {nearest=k;distance=dx;}
        }
        if(nearest==null || !nearest.isLetter()) return nearest;
        int boundary=Math.round(y);
        if(boundary<2 || boundary>3 || Math.abs(y-boundary)>verticalGap/2) return nearest;
        // In the gap between staggered letter rows, use the closest letter center.
        int adjacent=boundary==row?row-1:row+1;
        for(Key k:keys) if(k.row==adjacent && k.isLetter() && x>=k.left && x<k.right) {
            if(letterDistance(k,x,y)<letterDistance(nearest,x,y)) return k;
            break;
        }
        return nearest;
    }
    private static float letterDistance(Key k,float x,float y) {
        float dx=(x-k.x())/(k.right-k.left),dy=y-k.row-.5f;
        return dx*dx+dy*dy;
    }
    static boolean startsSwipe(Key start,Key current,float dx,float dy) {
        if(!start.isLetter() || current==start || current==null || !current.isLetter()) return false;
        return Math.hypot(dx/(start.right-start.left),dy)>=.65;
    }
    static int nextEnabled(int current,int mask) {
        for(int offset=1;offset<=LANG.length;offset++) {
            int candidate=(current+offset)%LANG.length;
            if((mask & (1<<candidate))!=0) return candidate;
        }
        return 0;
    }
    static boolean specialKey(String k) {
        return SHIFT.equals(k) || DEL.equals(k) || LANG_KEY.equals(k) || ENTER.equals(k)
            || PAGE.equals(k) || "?123".equals(k) || "ABC".equals(k);
    }
    static String hint(String k,int lang,boolean symbols) {
        String hint=corner(k,lang);
        return !symbols && !hint.isEmpty() && Character.isLetter(k.charAt(0))
            && !Character.isLetter(hint.charAt(0))?"":hint;
    }
    private static String corner(String k,int lang) {
        if(k.length()!=1) return "";
        int home=LETTERS[lang][1].indexOf(k);
        if(home>=0) return HOME_HINTS[lang].substring(home,home+1);
        int lower=LETTERS[lang][2].indexOf(k);
        if(lower>=0) return LOWER_HINTS[lang].substring(lower,lower+1).trim();
        if(lang==1 && k.equals("е")) return "ё";
        if(lang==2 && k.equals("г")) return "ґ";
        return "";
    }
    static String alternatives(String k,int lang,boolean symbols) {
        if(k.length()==1 && k.charAt(0)>='0' && k.charAt(0)<='9') {
            int digit=k.charAt(0)-'0';
            return "₀₁₂₃₄₅₆₇₈₉".substring(digit,digit+1)+"⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(digit);
        }
        String hint=hint(k,lang,symbols), others=letterAlternatives(k,lang).replace(k,"");
        if(hint.isEmpty()) return others;
        return hint+others.replace(hint,"");
    }
    static final class HoldMenu {
        final String options;
        final float left;
        final int primary;

        HoldMenu(Key key,String alternatives) {
            float width=key.right-key.left;
            int count=alternatives.length()+1;
            left=Math.max(0,Math.min(12-count*width,key.left-width));
            primary=Math.max(0,Math.min(count-1,Math.round((key.left-left)/width)));
            int base=primary==0?1:primary-1;
            StringBuilder items=new StringBuilder(count);
            int next=1;
            for(int i=0;i<count;i++) {
                if(i==primary) items.append(alternatives.charAt(0));
                else if(i==base) items.append(key.value);
                else items.append(alternatives.charAt(next++));
            }
            options=items.toString();
        }
    }
    private static String letterAlternatives(String k,int lang) {
        if (k.equals("і")) return "ії";
        if (k.equals("ь")) return "ьъ";
        if (k.equals("е")) return lang==2?"еє":"её";
        if (k.equals("г")) return "гґ";
        if (k.equals("и")) return lang==2?"иії":"ий";
        if (k.equals("ї")) return "їі";
        if (k.equals(",")) return ",'’«»";
        if (k.equals(".")) return ".?!…:;";
        String[] accents={"aáàâäãåæ","eéèêë","iíìîï","oóòôöõøœ","uúùûü","cçč","nñń","sšß","yýÿ","zžź"};
        for(String a:accents) if(a.startsWith(k)) return a;
        return "";
    }
}
