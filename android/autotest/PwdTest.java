import java.lang.reflect.*;
public class PwdTest{
 public static void main(String[] a)throws Exception{
  Class<?> c=Class.forName("wz.card.com.AccountManager");
  Method rand=c.getDeclaredMethod("randHex", int.class); rand.setAccessible(true);
  Method hash=c.getDeclaredMethod("hash", String.class, String.class); hash.setAccessible(true);
  String s1=(String)rand.invoke(null,16), s2=(String)rand.invoke(null,16);
  System.out.println("saltLen="+(s1.length()==32)+" saltDiff="+(!s1.equals(s2)));
  String h1=(String)hash.invoke(null,"abc12345",s1), h2=(String)hash.invoke(null,"abc12345",s1);
  String h3=(String)hash.invoke(null,"abc12346",s1);
  System.out.println("stable="+h1.equals(h2)+" diffPwd="+(!h1.equals(h3))+" hashLen="+h1.length());
 }
}
