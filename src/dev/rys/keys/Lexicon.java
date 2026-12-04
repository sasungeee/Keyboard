package dev.rys.keys;

import java.nio.ByteBuffer;
import java.util.*;

final class Lexicon {
    private final DictionaryIndex index;
    private final SwipePath.Alphabet alphabet;
    private final Map<String,Entry> learned=new HashMap<>();
    private final NavigableSet<Entry> frequent=new TreeSet<>(
        Comparator.<Entry>comparingInt(e->e.uses).reversed().thenComparing(e->e.word));
    private static final class Entry {
        final String word;
        final int rank;
        final SwipePath path,fast;
        int uses;
        Entry(String word,int rank,SwipePath path,SwipePath fast) {this.word=word;this.rank=rank;this.path=path;this.fast=fast;}
    }
    Lexicon(int lang,ByteBuffer data) {
        index=new DictionaryIndex(data);
        alphabet=new SwipePath.Alphabet(lang);
    }
    boolean setUses(String word,int uses) {
        if(uses<1 || word.length()<2 || word.length()>40) return false;
        Entry e=learned.get(word);
        if(e==null) {
            SwipePath path=alphabet.path(word);
            if(path==null) return false;
            int rank=index.find(word);
            e=new Entry(word,rank<0?index.size:rank,path,alphabet.path(word,SwipePath.FAST_CORNER_CUT));
            learned.put(word,e);
        }
        frequent.remove(e);e.uses=uses;frequent.add(e);
        return true;
    }
    void forget(String word) {
        Entry e=learned.remove(word);
        if(e!=null) frequent.remove(e);
    }
    private static void offerRank(int[] ranks,int rank) {
        if(rank<0) return;
        for(int i=0;i<ranks.length;i++) {
            if(rank==ranks[i]) return;
            if(rank<ranks[i]) {
                System.arraycopy(ranks,i,ranks,i+1,ranks.length-i-1);
                ranks[i]=rank;
                return;
            }
        }
    }
    private void appendRanks(List<String> result,int[] ranks) {
        for(int rank:ranks) if(rank<index.size && result.size()<3) {
            String word=index.word(rank);
            if(!result.contains(word)) result.add(word);
        }
    }
    List<String> prefix(String text,boolean personal) {
        List<String> result=new ArrayList<>(3);
        if(personal) for(Entry e:frequent) if(e.word.startsWith(text) && !e.word.equals(text)) {
            result.add(e.word);
            if(result.size()==3) return result;
        }
        int[] ranks={index.size,index.size,index.size};
        int from=index.bound(text,false),to=index.bound(text,true);
        for(int i=from;i<to;i++) {
            int rank=index.rankAt(i);
            if(rank<ranks[2] && index.length(rank)>text.length()) offerRank(ranks,rank);
        }
        appendRanks(result,ranks);
        if(result.size()<3 && text.length()>=3 && text.length()<=41) {
            Arrays.fill(ranks,index.size);
            Set<String> extra=new TreeSet<>();
            for(int i=0;i<text.length();i++) {
                String left=text.substring(0,i),right=text.substring(i);
                spelling(left+right.substring(1),text,personal,ranks,extra);
                if(right.length()>1) spelling(left+right.charAt(1)+right.charAt(0)+right.substring(2),text,personal,ranks,extra);
                for(char c:alphabet.spellingLetters) {
                    spelling(left+c+right.substring(1),text,personal,ranks,extra);
                    spelling(left+c+right,text,personal,ranks,extra);
                }
            }
            appendRanks(result,ranks);
            for(String word:extra) if(result.size()<3) result.add(word);
        }
        return result;
    }
    private void spelling(String candidate,String text,boolean personal,int[] ranks,Set<String> extra) {
        if(candidate.startsWith(text)) return;
        int rank=index.find(candidate);
        offerRank(ranks,rank);
        if(rank<0 && personal && learned.containsKey(candidate)) extra.add(candidate);
    }
    private final class Matches {
        final double[] scores={Double.MAX_VALUE,Double.MAX_VALUE,Double.MAX_VALUE};
        final List<String> words=new ArrayList<>(3);
        void offer(double score,int rank,String known) {
            if(score>=scores[2]) return;
            String word=known==null?index.word(rank):known;
            int old=words.indexOf(word);
            if(old>=0) {
                if(score>=scores[old]) return;
                words.remove(old);
                for(int j=old;j<2;j++) scores[j]=scores[j+1];
                scores[2]=Double.MAX_VALUE;
            }
            int i=0;
            while(i<words.size() && scores[i]<=score) i++;
            for(int j=2;j>i;j--) scores[j]=scores[j-1];
            scores[i]=score;words.add(i,word);
            if(words.size()>3) words.remove(3);
        }
    }
    private static double score(SwipePath trace,byte[] points,double ends,float length,int rank) {
        return SwipePath.shapeDistance(points,trace.points)+ends*.65
            +Math.abs(Math.log((trace.length+1)/(length+1)))*.9+.023*Math.log1p(rank);
    }
    List<String> swipe(SwipePath trace,boolean personal) {
        Matches best=new Matches();
        ByteBuffer data=index.data.duplicate();
        byte[] points=new byte[SwipePath.BYTES];
        for(int group=0;group<index.groups;group++) {
            double ends=SwipePath.endsDistance(index.endpoints(group),trace.points);
            if(ends>4.5) continue;
            int end=index.end(group);
            data.position(index.start(group));
            while(data.position()<end) {
                int rank=data.getInt();float length=data.getFloat();data.get(points);
                best.offer(score(trace,points,ends,length,rank),rank,null);
            }
        }
        if(personal) for(Entry e:frequent) {
            double ends=SwipePath.endsDistance(e.path.endpoints(),trace.points);
            if(ends<=4.5 && e.path.length>0) best.offer(Math.min(score(trace,e.path.points,ends,e.path.length,e.rank),
                score(trace,e.fast.points,ends,e.fast.length,e.rank))
                -Math.min(1.4,.28*Math.log1p(e.uses)),e.rank,e.word);
        }
        return best.words;
    }
}
