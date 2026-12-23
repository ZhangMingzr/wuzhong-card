import java.lang.reflect.*;
public class CryptTest{
 public static void main(String[] a)throws Exception{
  Class<?> c=Class.forName("wz.card.com.AccountSync");
  Method enc=c.getDeclaredMethod("encrypt", byte[].class, String.class); enc.setAccessible(true);
  Method dec=c.getDeclaredMethod("decrypt", byte[].class, String.class); dec.setAccessible(true);
  byte[] plain="{\"hello\":\"中文测试\"}".getBytes("UTF-8");
  byte[] e=(byte[])enc.invoke(null, plain, "abc12345");
  byte[] d=(byte[])dec.invoke(null, e, "abc12345");
  System.out.println("roundtrip="+new String(d,"UTF-8").equals(new String(plain,"UTF-8")));
  System.out.println("wrongpwd="+(dec.invoke(null,e,"abc12346")==null));
  byte[] t=e.clone(); t[t.length-1]^=1;
  System.out.println("tamper="+(dec.invoke(null,t,"abc12345")==null));
  byte[] empty=(byte[])enc.invoke(null, new byte[0], "中文密码123");
  System.out.println("cnPwd="+(dec.invoke(null,empty,"中文密码123")!=null));
 }
}
