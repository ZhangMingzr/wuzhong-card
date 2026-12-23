public class Probe {
  public static void main(String[] a) throws Exception {
    MiniMqtt A = new MiniMqtt("broker.emqx.io",1883,"probeA2",null,null);
    MiniMqtt B = new MiniMqtt("broker.emqx.io",1883,"probeB2",null,null);
    A.connect(); B.connect();
    A.subscribe("wzc/v1/room/probe2"); B.subscribe("wzc/v1/room/probe2");
    Thread.sleep(1200);
    A.publish("wzc/v1/room/probe2","{\"c\":\"probeA2\",\"t\":\"hi\"}",false);
    MiniMqtt.Received rb = B.waitFor(1500, m->true);
    System.out.println("B got=" + (rb==null?"null":rb.payload));
    MiniMqtt.Received ra = A.waitFor(300, m->true);
    System.out.println("A got=" + (ra==null?"null(self-no-echo)":ra.payload));
    A.disconnectClean(); B.disconnectClean();
    System.exit(0);
  }
}
