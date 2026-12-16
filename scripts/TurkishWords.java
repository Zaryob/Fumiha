import java.io.*; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*;

/**
 * Turns the Turkish Hunspell dictionary of the Turkish Data Depository (https://github.com/tdd-ai/hunspell-tr,
 * MPL-2.0) into the word automaton the app reads, app/src/main/assets/dictionaries/tr.dawg: every form the
 * dictionary allows, in lower case, as a minimal acyclic automaton.
 *
 *   java -Xmx8g scripts/TurkishWords.java <folder with tr_TR.dic and tr_TR.aff> app/src/main/assets/dictionaries/tr.dawg
 *
 * Every suffix rule of that dictionary adds a single ending to the stem, which is all this reads of them.
 * The file: "FDW1", the length and UTF-8 bytes of the alphabet, the root state's address, then the states.
 * A state is its arcs one after another; an arc is a byte, the letter's place in the alphabet in the low
 * five bits, 0x20 on a state's last arc, 0x40 when the word may end after it, 0x80 when nothing follows,
 * and otherwise how far back the next state lies, seven bits to a byte with the high bit for more.
 */
public class TurkishWords {
  static final class Node { int[] labels = new int[0]; Node[] next = new Node[0]; boolean fin; int id=-1;
    void add(int c, Node n){ labels=Arrays.copyOf(labels,labels.length+1); next=Arrays.copyOf(next,next.length+1); labels[labels.length-1]=c; next[next.length-1]=n; }
    String sig(){ StringBuilder b=new StringBuilder(fin?"1":"0"); for(int i=0;i<labels.length;i++) b.append(',').append(labels[i]).append(':').append(next[i].id); return b.toString(); } }
  public static void main(String[] a) throws Exception {
    Locale tr = Locale.forLanguageTag("tr");
    Map<String,String> suffix = new HashMap<>();
    for (String line : Files.readAllLines(Paths.get(a[0]+"/tr_TR.aff"), StandardCharsets.UTF_8)) {
      String[] p = line.trim().split("\\s+"); if (p.length>=5 && p[0].equals("SFX")) suffix.put(p[1], p[3].equals("0")?"":p[3]); }
    ArrayList<String> words = new ArrayList<>(7_000_000);
    try (BufferedReader r = Files.newBufferedReader(Paths.get(a[0]+"/tr_TR.dic"), StandardCharsets.UTF_8)) {
      r.readLine(); String line;
      while ((line=r.readLine())!=null) { if (line.isEmpty()) continue; int s=line.indexOf('/'); String stem=(s<0?line:line.substring(0,s)).toLowerCase(tr);
        words.add(stem); if (s>=0) for (String f: line.substring(s+1).split(",")) { String x=suffix.get(f); if (x!=null) words.add(stem+x.toLowerCase(tr)); } } }
    Collections.sort(words); 
    // alphabet
    TreeSet<Character> chars=new TreeSet<>(); for (String w: words) for (char c: w.toCharArray()) chars.add(c);
    StringBuilder alpha=new StringBuilder(); for(char c:chars) alpha.append(c); String alphabet=alpha.toString();
    // Daciuk incremental minimal DAWG
    HashMap<String,Node> register=new HashMap<>(); int[] ids={0};
    Node root=new Node(); String prev="";
    ArrayList<Node> path=new ArrayList<>(); path.add(root);
    for (String w: words) {
      if (w.equals(prev)) continue;
      int common=0; while(common<w.length()&&common<prev.length()&&w.charAt(common)==prev.charAt(common)) common++;
      for (int i=path.size()-1;i>common;i--) { Node child=path.get(i); Node parent=path.get(i-1);
        if (child.id<0){ String sg=child.sig(); Node ex=register.get(sg); if(ex!=null){ parent.next[parent.next.length-1]=ex; } else { child.id=ids[0]++; register.put(sg,child);} }
        path.remove(i); }
      Node cur=path.get(path.size()-1);
      for (int i=common;i<w.length();i++){ Node n=new Node(); cur.add(alphabet.indexOf(w.charAt(i)), n); path.add(n); cur=n; }
      cur.fin=true; prev=w; }
    for (int i=path.size()-1;i>0;i--) { Node child=path.get(i); Node parent=path.get(i-1);
      if (child.id<0){ String sg=child.sig(); Node ex=register.get(sg); if(ex!=null){ parent.next[parent.next.length-1]=ex; } else { child.id=ids[0]++; register.put(sg,child);} } }
    // serialize: post-order; each state = arcs; arc = label(1B) | flags(1B: bit0 last, bit1 target final) | target address varint (0 = no arcs)
    IdentityHashMap<Node,Integer> addr=new IdentityHashMap<>(); ByteArrayOutputStream out=new ByteArrayOutputStream();
    out.write(0); // address 0 reserved: no arcs
    long arcs=0;
    // iterative post-order
    ArrayDeque<Object[]> st=new ArrayDeque<>(); st.push(new Object[]{root,0});
    while(!st.isEmpty()){ Object[] top=st.peek(); Node n=(Node)top[0]; int i=(Integer)top[1];
      if (addr.containsKey(n)) { st.pop(); continue; }
      if (i<n.next.length){ top[1]=i+1; Node c=n.next[i]; if(!addr.containsKey(c)) st.push(new Object[]{c,0}); continue; }
      st.pop();
      if (n.labels.length==0){ addr.put(n,0); continue; }
      addr.put(n,out.size());
      for (int k=0;k<n.labels.length;k++){ Node c=n.next[k]; int at=out.size(); int t=addr.get(c);
        // label in the low five bits, then: last arc of the state, target accepts, target has no arcs
        out.write(n.labels[k] | (k==n.labels.length-1?0x20:0) | (c.fin?0x40:0) | (t==0?0x80:0));
        if (t!=0) { int d=at-t; do { int x=d&0x7f; d>>>=7; out.write(d!=0? x|0x80 : x);} while(d!=0); } arcs++; } }
    byte[] body=out.toByteArray();
    try (DataOutputStream f=new DataOutputStream(new FileOutputStream(a[1]))) {
      byte[] al=alphabet.getBytes(StandardCharsets.UTF_8); f.writeInt(0x46445731); f.writeInt(al.length); f.write(al); f.writeInt(addr.get(root)); f.write(body); }
    System.out.println(words.size()+" forms, "+register.size()+" states, "+arcs+" arcs, "+body.length+" bytes");
  }

  static boolean has(byte[] b,int state,String alpha,String w){ boolean fin=false;
    for (int i=0;i<w.length();i++){ int c=alpha.indexOf(w.charAt(i)); if(c<0||state==0) return false; int p=state; boolean found=false;
      while(true){ int at=p; int v=b[p++]&0xff; int t=0;
        if ((v&0x80)==0) { int d=0,sh=0,x; do{ x=b[p++]&0xff; d|=(x&0x7f)<<sh; sh+=7;}while((x&0x80)!=0); t=at-d; }
        if((v&0x1f)==c){ state=t; fin=(v&0x40)!=0; found=true; break;} if((v&0x20)!=0) break; }
      if(!found) return false; }
    return fin; }
}
