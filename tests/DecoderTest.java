package dev.rys.keys;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

public class DecoderTest {
    public static void main(String[] args) throws Exception {
        checkPersonalization();
        checkCorrections();
        checkSwipeUndo();
        checkLayouts();
        checkTouchTargets();
        checkCapitalization();
        String[][] samples={
            {"hello","keyboard","tomorrow","fuck","coffee","groceries","commuting","appointment"},
            {"привет","спасибо","завтра","блять","клавиатура","договорились","перезвоню","послезавтра"},
            {"привіт","дякую","п'ятниця","пиздець","їхати","домовилися","зателефоную","поспілкуватися"}
        };
        Random noise=new Random(42);
        int tries=0,first=0;
        for(int lang=0;lang<3;lang++) {
            Lexicon book;
            try(FileChannel input=FileChannel.open(Paths.get(args[0],Layout.LANG[lang]+".kdx"))) {
                ByteBuffer data=input.map(FileChannel.MapMode.READ_ONLY,0,input.size());
                DictionaryIndex index=new DictionaryIndex(data);
                if(index.size!=(lang==0?300000:500000) || index.find(index.word(index.size-1))!=index.size-1)
                    throw new AssertionError("Incomplete dictionary "+lang);
                book=new Lexicon(lang,data);
            }
            if(lang==1) checkImpreciseSwipes(book);
            String[][] common={{"morn","morning"},{"хоро","хорошо"},{"сьогод","сьогодні"}};
            if(!book.prefix(common[lang][0],false).get(0).equals(common[lang][1]))
                throw new AssertionError("Unexpected first completion for "+common[lang][0]);
            Map<Character,Layout.Key> keys=new HashMap<>();
            for(Layout.Key k:Layout.keys(lang,-1)) if(k.value.length()==1) keys.put(k.value.charAt(0),k);
            if(lang==2) keys.put('ї',keys.get('і'));
            for(String word:samples[lang]){
                if(word.equals("клавиатура") || word.equals("перезвоню") || word.equals("appointment")
                    || word.equals("домовилися")) {
                    for(float cornerCut:new float[]{.16f,.19f}) {
                        List<float[]> fast=new ArrayList<>();
                        for(int i=0;i<word.length();i++) {
                            Layout.Key k=keys.get(word.charAt(i));
                            // A fast finger turns short of the key, with one sample near each bend.
                            float cut=i==0 || i==word.length()-1?0:cornerCut+(i%3-1)*.008f;
                            Layout.Key a=keys.get(word.charAt(Math.max(0,i-1)));
                            Layout.Key b=keys.get(word.charAt(Math.min(word.length()-1,i+1)));
                            fast.add(new float[]{k.x()+cut*(a.x()+b.x()-2*k.x()),
                                k.row+.5f+cut*(a.row+b.row-2*k.row)});
                        }
                        List<String> result=book.swipe(new SwipePath(fast),false);
                        if(!result.get(0).equals(word)) throw new AssertionError("Fast swipe "+word+" "+result);
                    }
                }
                if(!book.prefix(word.substring(0,word.length()-1),false).contains(word)) throw new AssertionError("prefix "+word);
                for(int run=0;run<5;run++){
                    List<float[]> line=new ArrayList<>();
                    for(char c:word.toCharArray()) {
                        if(c=='\'') continue;
                        Layout.Key k=keys.get(c);
                        line.add(new float[]{k.x()+(noise.nextFloat()-.5f)*.45f,k.row+.5f+(noise.nextFloat()-.5f)*.45f});
                    }
                    List<String> words=book.swipe(new SwipePath(line),false);tries++;
                    if(words.get(0).equals(word)) first++;
                    if(!words.contains(word)) throw new AssertionError(word+" "+words);
                }
            }
        }
        System.out.println("Top three: "+tries+"/"+tries+"; first: "+first+"/"+tries);
    }

    private static void checkSwipeUndo() {
        SwipeUndo undo=new SwipeUndo("запросит",5);
        if(!undo.atCursor(13,13) || undo.atCursor(12,12) || undo.atCursor(13,15)
            || !undo.matches("запросит") || undo.matches("завалят") || undo.matches(null))
            throw new AssertionError("Swipe undo must match the inserted text and caret");
        SwipeUndo unknown=new SwipeUndo("кино",-1);
        if(!unknown.atCursor(7,7) || unknown.atCursor(6,7))
            throw new AssertionError("Selection with unavailable extracted text");
    }

    private static void checkImpreciseSwipes(Lexicon book) {
        SwipePath.Alphabet alphabet=new SwipePath.Alphabet(1);
        Random noise=new Random(31);
        String[] words=("запросит слово пока руки пора дома кино было стол вода город когда потом экран "
            +"плита школа письмо ответ можно запрос").split(" ");
        int first=0;
        for(String word:words) {
            int correct=0;
            for(int run=0;run<24;run++) {
                List<float[]> line=new ArrayList<>();
                for(int i=0;i<word.length();i++) {
                    float[] key=alphabet.centers.get(word.charAt(i));
                    float[] prev=alphabet.centers.get(word.charAt(Math.max(0,i-1)));
                    float[] next=alphabet.centers.get(word.charAt(Math.min(word.length()-1,i+1)));
                    float cut=i==0 || i==word.length()-1?0:noise.nextFloat()*.16f;
                    line.add(new float[]{
                        key[0]+cut*(prev[0]+next[0]-2*key[0])+(noise.nextFloat()-.5f)*.65f,
                        key[1]+cut*(prev[1]+next[1]-2*key[1])+(noise.nextFloat()-.5f)*.65f});
                }
                if(book.swipe(new SwipePath(line),false).get(0).equals(word)) correct++;
            }
            if(word.equals("запросит") && correct<18)
                throw new AssertionError("запросит recognized only "+correct+"/24 times");
            first+=correct;
        }
        if(first<380) throw new AssertionError("Mixed corner cuts: "+first+"/480");
        System.out.println("Mixed corner cuts, first: "+first+"/480");
    }

    private static void checkLayouts() {
        for(int lang=0;lang<3;lang++) {
            List<Layout.Key> letters=Layout.keys(lang,-1);
            checkCenter(letters,Layout.SPACE,.54f);
            checkCenter(letters,Layout.ENTER,.92f);
            checkCenter(letters,lang==0?"a":"ф",lang==0?.10f:1f/22);
            checkCenter(letters,lang==0?"z":"я",lang==0?.20f:.1533f);
            for(Layout.Key k:letters) {
                for(boolean symbols:new boolean[]{true,false}) {
                    String hint=Layout.hint(k.value,lang,symbols);
                    String choices=Layout.alternatives(k.value,lang,symbols);
                    if(!choices.startsWith(hint)) throw new AssertionError("Incorrect long press on "+k.value);
                    if(choices.isEmpty()) continue;
                    Layout.HoldMenu menu=new Layout.HoldMenu(k,choices);
                    float width=k.right-k.left;
                    if(menu.left<0 || menu.left+width*menu.options.length()>12.001f
                        || menu.options.charAt(menu.primary)!=choices.charAt(0)
                        || !menu.options.contains(k.value) || menu.options.length()!=choices.length()+1)
                        throw new AssertionError("Invalid menu on "+k.value);
                    if(k.value.equals("ь") && (!menu.options.equals("ьъ") || menu.primary!=1
                        || Math.abs(k.x()-width-menu.left-width/2)>.001f))
                        throw new AssertionError("Hold ь for ъ or slide left for ь");
                    if(!symbols && Character.isLetter(k.value.charAt(0)))
                        for(char option:menu.options.toCharArray())
                            if(!Character.isLetter(option)) throw new AssertionError("Unexpected symbol on "+k.value);
                }
            }
            for(int page=-1;page<Layout.SYMBOLS.length;page++) {
                List<Layout.Key> keys=Layout.keys(lang,page);
                float letterWidth=(lang==0?1.2f:12f/11);
                for(Layout.Key k:keys) {
                    if(Layout.hit(keys,k.x(),k.row+.5f,.2f)!=k) throw new AssertionError("Missed center of "+k.value);
                    if(k.row==0) for(boolean symbols:new boolean[]{false,true}) {
                        int digit=Integer.parseInt(k.value);
                        String forms=Layout.alternatives(k.value,lang,symbols);
                        Layout.HoldMenu menu=new Layout.HoldMenu(k,forms);
                        if(forms.length()!=2 || forms.charAt(0)!="₀₁₂₃₄₅₆₇₈₉".charAt(digit)
                            || forms.charAt(1)!="⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(digit)
                            || menu.options.charAt(menu.primary)!=forms.charAt(0)
                            || menu.options.indexOf(forms.charAt(1))<0 || !menu.options.contains(k.value))
                            throw new AssertionError("Digit menu for "+k.value);
                    }
                    if(k.left<-.0001 || k.right>12.0001) throw new AssertionError("Key outside layout");
                    if((k.value.equals(Layout.DEL) || k.value.equals(Layout.SHIFT)
                        || k.value.equals(Layout.ENTER) || k.value.equals("?123"))
                        && k.right-k.left<=letterWidth)
                        throw new AssertionError("Action key too narrow: "+k.value);
                    for(Layout.Key other:keys) if(k!=other && k.row==other.row &&
                        Math.min(k.right,other.right)-Math.max(k.left,other.left)>.0001)
                        throw new AssertionError("Overlapping keys");
                }
            }
        }
        if(!Layout.hint("в",1,true).equals("₽") || !Layout.hint("в",2,true).equals("$")
            || !Layout.hint("г",2,false).equals("ґ") || !Layout.hint("е",1,false).equals("ё")
            || !Layout.alternatives("і",2,false).contains("ї") || !Layout.alternatives("a",0,false).contains("á")
            || !Layout.hint("в",1,false).isEmpty() || !Layout.alternatives(",",1,false).startsWith("'"))
            throw new AssertionError("Missing language-specific alternate");
        for(int mask=1;mask<8;mask++) {
            int lang=Layout.nextEnabled(0,mask),visited=0;
            for(int i=0;i<3;i++){visited|=1<<lang;lang=Layout.nextEnabled(lang,mask);}
            if(visited!=mask) throw new AssertionError("Language mask "+mask);
        }
    }
    private static void checkTouchTargets() {
        List<Layout.Key> keys=Layout.keys(0,-1);
        if(!Layout.hit(keys,0,2.5f,.2f).value.equals("a") || !Layout.hit(keys,11.99f,2.5f,.2f).value.equals("l")
            || !Layout.hit(keys,1.19f,1.99f,.2f).value.equals("a") || !Layout.hit(keys,1.8f,2.01f,.2f).value.equals("w")
            || !Layout.hit(keys,1.19f,1.89f,.2f).value.equals("q") || !Layout.hit(keys,1.19f,1.99f,0).value.equals("q")
            || !Layout.hit(keys,1,3.01f,.2f).value.equals(Layout.SHIFT) || !Layout.hit(keys,11,3.01f,.2f).value.equals(Layout.DEL)
            || Layout.hit(keys,2,-.01f,.2f)!=null || Layout.hit(keys,12,3,.2f)!=null)
            throw new AssertionError("Incorrect touch target near key edge");
        Layout.Key a=Layout.hit(keys,1.2f,2.5f,.2f), s=Layout.hit(keys,2.4f,2.5f,.2f);
        if(Layout.startsSwipe(a,a,1.05f,.1f) || Layout.startsSwipe(a,s,.12f,.03f)
            || !Layout.startsSwipe(a,s,1.2f,.1f))
            throw new AssertionError("Tap drift or intentional swipe misclassified");
    }
    private static void checkCapitalization() {
        String[] boundaries={"","  ","Привет.","Что?! ","«Да!» ","yes…","текст\n","Hello. \""};
        for(String text:boundaries) if(!Capitalization.atBoundary(Capitalization.SENTENCES,text))
            throw new AssertionError("Missing sentence boundary after "+text);
        if(Capitalization.atBoundary(Capitalization.OFF,"") || Capitalization.atBoundary(Capitalization.WORDS,null)
            || Capitalization.atBoundary(Capitalization.SENTENCES,"hello ") || Capitalization.atBoundary(Capitalization.SENTENCES,"да, ")
            || !Capitalization.atBoundary(Capitalization.WORDS,"два ") || Capitalization.atBoundary(Capitalization.WORDS,"п’")
            || Capitalization.atBoundary(Capitalization.WORDS,"ї") || !Capitalization.atBoundary(Capitalization.WORDS,""))
            throw new AssertionError("Incorrect capitalization mode");
    }
    private static void checkCenter(List<Layout.Key> keys,String value,float fraction) {
        for(Layout.Key k:keys) if(k.value.equals(value) && Math.abs(k.x()/12-fraction)<.001f) return;
        throw new AssertionError("Incorrect key position: "+value);
    }
    private static void checkCorrections() {
        SwipePath.Alphabet keyboard=new SwipePath.Alphabet(0);
        SwipePath original=keyboard.path("cat");
        SwipeCorrections learned=new SwipeCorrections("");
        learned.remember(original.points,"kitten");
        learned=new SwipeCorrections(learned.save());
        List<float[]> similar=new ArrayList<>();
        for(char c:"cat".toCharArray()) {
            float[] center=keyboard.centers.get(c);
            similar.add(new float[]{center[0]+.19f,center[1]-.12f});
        }
        List<String> defaults=Arrays.asList("cat","cast","cats");
        List<String> matches=new ArrayList<>(defaults);
        learned.suggest(new SwipePath(similar),matches);
        if(!matches.equals(Arrays.asList("cat","kitten","cast"))) throw new AssertionError("Missing manual replacement");
        learned.suggest(original,matches);
        if(matches.size()!=3 || Collections.frequency(matches,"kitten")!=1) throw new AssertionError("Duplicate correction");
        matches=new ArrayList<>(defaults);
        learned.suggest(keyboard.path("cut"),matches);
        if(!matches.equals(defaults)) throw new AssertionError("Correction on unrelated path with same endpoints");
    }
    private static void checkPersonalization() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        CompileDictionary.compile(0,new StringReader("cat\ncattle\ncats\n"),new DataOutputStream(bytes));
        Lexicon book=new Lexicon(0,ByteBuffer.wrap(bytes.toByteArray()));
        book.setUses("catt",8);
        book.setUses("cattle",3);
        if(!book.prefix("ca",true).get(0).equals("catt") || book.prefix("ca",false).contains("catt"))
            throw new AssertionError("Learned prefix");
        List<float[]> trace=new ArrayList<>();
        for(char c:"cat".toCharArray()) for(Layout.Key key:Layout.keys(0,-1))
            if(key.value.equals(String.valueOf(c))) trace.add(new float[]{key.x(),key.row+.5f});
        if(!book.swipe(new SwipePath(trace),true).get(0).equals("catt") || book.swipe(new SwipePath(trace),false).contains("catt"))
            throw new AssertionError("Personalized swipe");
        book.forget("catt");
        if(book.prefix("ca",true).contains("catt") || book.swipe(new SwipePath(trace),true).contains("catt"))
            throw new AssertionError("Eviction");
    }
}
