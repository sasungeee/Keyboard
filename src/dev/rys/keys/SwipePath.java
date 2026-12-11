package dev.rys.keys;

import java.util.*;

final class SwipePath {
    static final int SAMPLES=20, PRECISION=16, BYTES=2*SAMPLES;
    static final float FAST_CORNER_CUT=.18f;
    final byte[] points;
    final float length;

    final float[][] turns;

    SwipePath(List<float[]> line) {this(line,true);}
    private SwipePath(List<float[]> line,boolean gesture) {
        if(gesture) {
            List<float[]> corners=new ArrayList<>();
            corners.add(line.get(0));
            simplify(line,0,line.size()-1,corners,0);
            turns=corners.toArray(new float[0][]);
        } else turns=null;
        length=length(line);
        float[] sampled=sample(line,length);
        points=new byte[BYTES];
        for(int i=0;i<BYTES;i++) {
            // A finger can stray outside the board while the view still owns the gesture.
            points[i]=(byte)Math.max(0,Math.min(255,Math.round(sampled[i]*PRECISION)));
        }
    }
    int endpoints() {
        return (points[0]&255)<<24 | (points[1]&255)<<16 | (points[BYTES-2]&255)<<8 | (points[BYTES-1]&255);
    }
    static double endsDistance(int ends,byte[] b) {
        return squared((ends>>>24)-(b[0]&255))+squared(((ends>>>16)&255)-(b[1]&255))
            +squared(((ends>>>8)&255)-(b[BYTES-2]&255))+squared((ends&255)-(b[BYTES-1]&255));
    }
    private static double squared(int diff) {return diff*diff/(double)(PRECISION*PRECISION);}
    static double shapeDistance(byte[] a,byte[] b) {
        int sum=0;
        for(int i=0;i<BYTES;i++) {
            int diff=(a[i]&255)-(b[i]&255);
            sum+=diff*diff;
        }
        return sum/(double)(PRECISION*PRECISION*SAMPLES);
    }
    static final class Alphabet {
        final Map<Character,float[]> centers=new HashMap<>();
        final char[] spellingLetters;
        Alphabet(int lang) {
            for(Layout.Key key:Layout.keys(lang,-1)) {
                if(key.value.length()==1) centers.put(key.value.charAt(0),new float[]{key.x(),key.row+.5f});
            }
            for(Layout.Key key:Layout.keys(lang,-1)) {
                if(key.value.length()!=1 || !Character.isLetter(key.value.charAt(0))) continue;
                for(char alternate:Layout.alternatives(key.value,lang,false).toCharArray())
                    centers.putIfAbsent(alternate,centers.get(key.value.charAt(0)));
            }
            StringBuilder letters=new StringBuilder("'");
            for(char c:centers.keySet()) if(Character.isLetter(c)) letters.append(c);
            spellingLetters=letters.toString().toCharArray();
        }
        SwipePath path(String word) {return path(word,0);}
        SwipePath path(String word,float cornerCut) {
            List<float[]> line=new ArrayList<>();
            for(char c:word.toCharArray()) {
                if(c=='\'') continue;
                float[] p=centers.get(c);
                if(p==null || !Character.isLetter(c)) return null;
                if(cornerCut>0 || line.isEmpty() || line.get(line.size()-1)!=p) line.add(p);
            }
            if(line.isEmpty()) return null;
            if(cornerCut>0) {
                List<float[]> rounded=new ArrayList<>(line);
                for(int i=1;i<line.size()-1;i++) {
                    float[] a=line.get(i-1),b=line.get(i),c=line.get(i+1);
                    rounded.set(i,new float[]{b[0]+cornerCut*(a[0]+c[0]-2*b[0]),
                        b[1]+cornerCut*(a[1]+c[1]-2*b[1])});
                }
                return new SwipePath(rounded,false);
            }
            return new SwipePath(line,false);
        }
    }
    static float distanceSquared(float[] p,float[] a,float bx,float by) {
        float dx=bx-a[0],dy=by-a[1];
        float fraction=((p[0]-a[0])*dx+(p[1]-a[1])*dy)/Math.max(.00001f,dx*dx+dy*dy);
        fraction=Math.max(0,Math.min(1,fraction));
        dx=p[0]-a[0]-fraction*dx;
        dy=p[1]-a[1]-fraction*dy;
        return dx*dx+dy*dy;
    }
    // Keep deliberate bends while ignoring wobble inside a key.
    private static void simplify(List<float[]> line,int start,int end,List<float[]> corners,int depth) {
        float[] a=line.get(start),b=line.get(end);
        int split=-1;
        float largest=.32f*.32f;
        for(int i=start+1;i<end;i++) {
            float error=distanceSquared(line.get(i),a,b[0],b[1]);
            if(error>largest) {largest=error;split=i;}
        }
        if(split>=0 && depth<8) {
            simplify(line,start,split,corners,depth+1);
            simplify(line,split,end,corners,depth+1);
        } else corners.add(b);
    }
    private static float gap(float[] a,float[] b) {
        return (float)Math.hypot(a[0]-b[0],a[1]-b[1]);
    }
    private static float length(List<float[]> line) {
        float result=0;
        for(int i=1;i<line.size();i++) result+=gap(line.get(i-1),line.get(i));
        return result;
    }
    private static float[] sample(List<float[]> line,float length) {
        float[] result=new float[2*SAMPLES];
        int end=1;
        float before=0;
        for(int i=0;i<SAMPLES;i++) {
            float target=length*i/(SAMPLES-1);
            while(end<line.size()-1 && before+gap(line.get(end-1),line.get(end))<target) {
                before+=gap(line.get(end-1),line.get(end++));
            }
            float[] a=line.get(end-1),b=line.get(Math.min(end,line.size()-1));
            float t=Math.min(1,(target-before)/Math.max(.00001f,gap(a,b)));
            result[2*i]=a[0]+(b[0]-a[0])*t;
            result[2*i+1]=a[1]+(b[1]-a[1])*t;
        }
        return result;
    }
}
