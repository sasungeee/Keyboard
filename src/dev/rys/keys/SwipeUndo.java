package dev.rys.keys;

// Positions and lengths use UTF-16 offsets, as required by InputConnection.
final class SwipeUndo {
    final String word;
    int end;

    SwipeUndo(String word,int start) {
        this.word=word;
        end=start<0?-1:start+word.length();
    }
    boolean atCursor(int start,int stop) {
        return start>=0 && start==stop && (end<0 || start==end);
    }
    boolean matches(CharSequence before) {
        return before!=null && word.contentEquals(before);
    }
}
