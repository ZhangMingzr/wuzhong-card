public class Probe4 {
  public static void main(String[] a) throws Exception {
    MiniMqtt c = new MiniMqtt("127.0.0.1",18831,"relay1",null,null);
    c.connect();
    Thread.sleep(300);
    c.subscribe("wzc/v1/room/relaytopic");
    Thread.sleep(300);
    c.publish("wzc/v1/room/relaytopic","{\"via\":\"relay\"}",false);
    Thread.sleep(500);
    c.disconnectClean();
    System.exit(0);
  }
}
