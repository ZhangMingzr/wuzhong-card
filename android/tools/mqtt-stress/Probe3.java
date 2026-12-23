public class Probe3 {
  public static void main(String[] a) throws Exception {
    MiniMqtt c = new MiniMqtt("broker.emqx.io",1883,"javasub3",null,null);
    c.connect();
    c.subscribe("wzc/v1/room/roundtrip");
    MiniMqtt.Received r = c.waitFor(6000, m->true);
    System.out.println("JAVA SUB GOT=" + (r==null?"null":r.payload));
    c.disconnectClean();
    System.exit(0);
  }
}
