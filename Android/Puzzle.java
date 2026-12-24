package local.screenbreak.fresh;
import java.util.*;
/** One challenge: tap the tiles whose labels match answer, in order. */
final class Puzzle {
    static final int MATH=0, MEMORY=1, ORDER=2, SERIES=3, WORD=4, KINDS=5;
    static final String[] words={"PRESENT","FOCUS","BREATHE","OUTSIDE","PATIENT","CHOICE","MOMENT","LISTEN","STRETCH","AWAKE"};
    final int kind,columns;
    final String title,prompt;
    final String[] tiles,answer;
    int at;
    private Puzzle(int kind,String title,String prompt,int columns,String[] tiles,String[] answer){
        this.kind=kind;this.title=title;this.prompt=prompt;this.columns=columns;this.tiles=tiles;this.answer=answer;
    }
    boolean solved(){return at==answer.length;}
    /** False means a wrong tap, which should be answered with a new puzzle. */
    boolean tap(String label){
        if(solved()||!answer[at].equals(label))return false;
        at++;return true;
    }
    static Puzzle next(Random r,int previous){
        int kind=r.nextInt(KINDS);
        if(kind==previous)kind=(kind+1+r.nextInt(KINDS-1))%KINDS;
        return make(r,kind);
    }
    static Puzzle make(Random r,int kind){
        if(kind==MATH){
            int a=12+r.nextInt(18),b=3+r.nextInt(7),c=11+r.nextInt(39);
            return new Puzzle(kind,"Do the math",a+" × "+b+" + "+c,5,digits(),split(a*b+c));
        }
        if(kind==SERIES){
            int first=2+r.nextInt(8),step=2+r.nextInt(6),grow=1+r.nextInt(4);
            StringBuilder s=new StringBuilder();
            int v=first;
            for(int i=0;i<4;i++){s.append(v).append(", ");v+=step+grow*i;}
            return new Puzzle(kind,"What comes next?",s+"?",5,digits(),split(v));
        }
        if(kind==ORDER){
            TreeSet<Integer> set=new TreeSet<>();
            while(set.size()<9)set.add(10+r.nextInt(90));
            List<String> sorted=new ArrayList<>();
            for(int n:set)sorted.add(String.valueOf(n));
            List<String> tiles=new ArrayList<>(sorted);
            Collections.shuffle(tiles,r);
            boolean down=r.nextBoolean();
            if(down)Collections.reverse(sorted);
            return new Puzzle(kind,"Put them in order",down?"Tap highest to lowest":"Tap lowest to highest",3,tiles.toArray(new String[0]),sorted.toArray(new String[0]));
        }
        if(kind==WORD){
            String word=words[r.nextInt(words.length)];
            LinkedHashSet<String> letters=new LinkedHashSet<>();
            for(char c:word.toCharArray())letters.add(String.valueOf(c));
            while(letters.size()<10)letters.add(String.valueOf((char)('A'+r.nextInt(26))));
            List<String> tiles=new ArrayList<>(letters);
            Collections.shuffle(tiles,r);
            String[] answer=new String[word.length()];
            for(int i=0;i<answer.length;i++)answer[i]=String.valueOf(word.charAt(answer.length-1-i));
            return new Puzzle(kind,"Spell it backwards",word,5,tiles.toArray(new String[0]),answer);
        }
        String[] tiles=new String[9],answer=new String[5];
        for(int i=0;i<9;i++)tiles[i]=String.valueOf(i+1);
        int last=-1;
        for(int i=0;i<answer.length;i++){
            int n;do n=r.nextInt(9);while(n==last);
            last=n;answer[i]=tiles[n];
        }
        return new Puzzle(MEMORY,"Remember the pattern","Watch, then repeat",3,tiles,answer);
    }
    private static String[] digits(){return "1 2 3 4 5 6 7 8 9 0".split(" ");}
    private static String[] split(int n){
        String s=String.valueOf(n);
        String[] out=new String[s.length()];
        for(int i=0;i<out.length;i++)out[i]=s.substring(i,i+1);
        return out;
    }
    /** Random top left corner in a free area, well away from the previous one. */
    static int[] spot(Random r,int freeX,int freeY,int[] previous){
        freeX=Math.max(0,freeX);freeY=Math.max(0,freeY);
        int[] best=null;
        double far=-1,enough=Math.hypot(freeX,freeY)*.35;
        for(int i=0;i<12;i++){
            int[] s={r.nextInt(freeX+1),r.nextInt(freeY+1)};
            if(previous==null)return s;
            double d=Math.hypot(s[0]-previous[0],s[1]-previous[1]);
            if(d>far){far=d;best=s;}
            if(far>=enough)break;
        }
        return best;
    }
}
