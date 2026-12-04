package dev.rys.keys;

final class Capitalization {
    static final int OFF=0, SENTENCES=1, WORDS=2;

    static boolean atBoundary(int mode,CharSequence before) {
        if(mode==OFF || before==null) return false;
        int end=before.length();
        if(mode==WORDS && end>0) {
            int last=Character.codePointBefore(before,end);
            if(last=='\'' || last=='’') {
                return end==1 || !Character.isLetterOrDigit(Character.codePointBefore(before,end-1));
            }
            return !Character.isLetterOrDigit(last) && Character.getType(last)!=Character.NON_SPACING_MARK;
        }
        while(end>0) {
            char last=before.charAt(--end);
            if(last=='\n' || last=='\r' || ".!?…".indexOf(last)>=0) return true;
            if(!Character.isWhitespace(last) && !Character.isSpaceChar(last)
                    && "\"'“”‘’«»()[]".indexOf(last)<0) return false;
        }
        return true;
    }
}
