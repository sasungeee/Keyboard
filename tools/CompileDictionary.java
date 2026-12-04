package dev.rys.keys;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class CompileDictionary {
    private static final class Entry {
        final String word;
        final int rank;
        final SwipePath path;
        Entry(String word,int rank,SwipePath path) {this.word=word;this.rank=rank;this.path=path;}
    }
    static void compile(int lang,Reader input,DataOutputStream output) throws IOException {
        List<Entry> entries=new ArrayList<>();
        Map<Integer,List<Entry>> groups=new TreeMap<>();
        SwipePath.Alphabet alphabet=new SwipePath.Alphabet(lang);
        int characters=0;
        try(BufferedReader reader=new BufferedReader(input)) {
            String word;
            while((word=reader.readLine())!=null) {
                SwipePath path=alphabet.path(word);
                if(path==null) throw new IOException("Unsupported word: "+word);
                Entry entry=new Entry(word,entries.size(),path);
                entries.add(entry);characters+=word.length();
                if(path.length>0) {
                    List<Entry> group=groups.computeIfAbsent(path.endpoints(),k->new ArrayList<>());
                    group.add(entry);
                    SwipePath fast=alphabet.path(word,SwipePath.FAST_CORNER_CUT);
                    if(SwipePath.shapeDistance(path.points,fast.points)>.04)
                        group.add(new Entry(word,entry.rank,fast));
                }
            }
        }
        output.writeInt(DictionaryIndex.MAGIC);output.writeInt(entries.size());
        output.writeInt(characters);output.writeInt(groups.size());
        int offset=0;
        for(Entry e:entries) {output.writeInt(offset);offset+=e.word.length();}
        output.writeInt(offset);
        List<Entry> sorted=new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(e->e.word));
        for(Entry e:sorted) output.writeInt(e.rank);
        for(Entry e:entries) output.writeChars(e.word);
        int first=0;
        for(Map.Entry<Integer,List<Entry>> group:groups.entrySet()) {
            output.writeInt(group.getKey());output.writeInt(first);output.writeInt(group.getValue().size());
            first+=group.getValue().size();
        }
        for(List<Entry> group:groups.values()) for(Entry e:group) {
            output.writeInt(e.rank);output.writeFloat(e.path.length);output.write(e.path.points);
        }
    }
    public static void main(String[] args) throws IOException {
        for(int i=0;i<Layout.LANG.length;i++) {
            String lang=Layout.LANG[i];
            Path destination=Paths.get(args[0],lang+".kdx");
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(destination)))) {
                compile(i,Files.newBufferedReader(Paths.get("assets",lang+".txt")),out);
            }
        }
    }
}
