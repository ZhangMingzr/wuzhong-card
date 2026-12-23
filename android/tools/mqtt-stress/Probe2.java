public class Probe2 {
  public static void main(String[] x) throws Exception {
    MiniMqtt c = new MiniMqtt("127.0.0.1",18830,"loc1",null,null);
    c.connect();
    Thread.sleep(200);
    c.subscribe("wzc/v1/room/loc");
    c.publish("wzc/v1/room/loc","{\"t\":\"hi\"}",false);
    Thread.sleep(300);
    c.disconnectClean();
    System.exit(0);
  }
}
