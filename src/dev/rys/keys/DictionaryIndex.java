package dev.rys.keys;

import java.nio.ByteBuffer;

// The word pool is in frequency order. The sorted rank index serves prefix and
// spelling lookups, while swipe records with the same endpoints are contiguous.
final class DictionaryIndex {
    static final int MAGIC=0x4b425331, RECORD=8+SwipePath.BYTES;
    final ByteBuffer data;
    final int size, groups;
    private final int sorted, pool, descriptors, paths;
    DictionaryIndex(ByteBuffer data) {
        this.data=data;
        if(data.getInt(0)!=MAGIC) throw new IllegalArgumentException("Invalid keyboard dictionary");
        size=data.getInt(4);
        int characters=data.getInt(8);
        groups=data.getInt(12);
        sorted=16+4*(size+1);
        pool=sorted+4*size;
        descriptors=pool+2*characters;
        paths=descriptors+12*groups;
    }
    int endpoints(int group) {return data.getInt(descriptors+12*group);}
    int start(int group) {return paths+RECORD*data.getInt(descriptors+12*group+4);}
    int end(int group) {return start(group)+RECORD*data.getInt(descriptors+12*group+8);}
    int rankAt(int index) {return data.getInt(sorted+4*index);}
    private int offset(int rank) {return data.getInt(16+4*rank);}
    private char letter(int position) {return data.getChar(pool+2*position);}
    String word(int rank) {
        int start=offset(rank);
        char[] chars=new char[offset(rank+1)-start];
        for(int i=0;i<chars.length;i++) chars[i]=letter(start+i);
        return new String(chars);
    }
    int length(int rank) {return offset(rank+1)-offset(rank);}
    private int comparePrefix(int rank,String prefix) {
        int start=offset(rank), count=Math.min(offset(rank+1)-start,prefix.length());
        for(int i=0;i<count;i++) {
            int diff=letter(start+i)-prefix.charAt(i);
            if(diff!=0) return diff;
        }
        return count-prefix.length();
    }
    int bound(String text,boolean upper) {
        int low=0,high=size;
        while(low<high) {
            int mid=(low+high)>>>1;
            int cmp=comparePrefix(rankAt(mid),text);
            if(cmp<0 || (upper && cmp==0)) low=mid+1;
            else high=mid;
        }
        return low;
    }
    int find(String word) {
        int index=bound(word,false);
        if(index==size) return -1;
        int rank=rankAt(index);
        return length(rank)==word.length() && comparePrefix(rank,word)==0?rank:-1;
    }
}
