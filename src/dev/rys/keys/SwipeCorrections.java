package dev.rys.keys;

import java.util.*;

final class SwipeCorrections {
    private static final int LIMIT=128;
    private static final class Example {
        final byte[] points;
        final String word;
        Example(byte[] points,String word) {this.points=points;this.word=word;}
    }
    private final List<Example> samples=new ArrayList<>();

    SwipeCorrections(String saved) {
        for(String row:saved.split("\n")) {
            int split=row.indexOf('\t');
            if(split!=SwipePath.BYTES*2 || split==row.length()-1) continue;
            byte[] path=new byte[SwipePath.BYTES];
            boolean valid=true;
            for(int i=0;i<path.length;i++) {
                int high=Character.digit(row.charAt(2*i),16),low=Character.digit(row.charAt(2*i+1),16);
                if(high<0 || low<0) {valid=false;break;}
                path[i]=(byte)(high*16+low);
            }
            if(valid) remember(path,row.substring(split+1));
        }
    }
    void remember(byte[] path,String word) {
        samples.removeIf(example->Arrays.equals(example.points,path));
        samples.add(new Example(path,word));
        if(samples.size()>LIMIT) samples.remove(0);
    }
    String save() {
        StringBuilder result=new StringBuilder();
        for(Example e:samples) {
            for(byte b:e.points) result.append(Character.forDigit((b&255)>>>4,16)).append(Character.forDigit(b&15,16));
            result.append('\t').append(e.word).append('\n');
        }
        return result.toString();
    }
    void suggest(SwipePath trace,List<String> words) {
        double best=.38;
        String match=null;
        for(Example e:samples) {
            if(SwipePath.endsDistance(trace.endpoints(),e.points)>1.5) continue;
            double distance=SwipePath.shapeDistance(trace.points,e.points);
            if(distance<=best) {best=distance;match=e.word;}
        }
        if(match!=null && !words.contains(match)) {
            words.add(Math.min(1,words.size()),match);
            if(words.size()>3) words.remove(3);
        }
    }
}
