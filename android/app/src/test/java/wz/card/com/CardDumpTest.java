package wz.card.com;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Field;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CardDumpTest {
    @Test
    public void dump() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (CardDef d : CardLibrary.ALL) {
            sb.append(d.id).append('\t').append(d.name).append('\t').append(d.stars);
            sb.append('\t').append(d.qinOnly ? "QIN" : "").append(d.sgOnly ? "SG" : "")
              .append(d.redStar ? "RED" : "").append(CardLibrary.isRanged(d) ? "RANGED" : "")
              .append(d.virtual ? "VIRT" : "");
            for (Skill s : d.skills) {
                sb.append('\t').append(s.type).append(':').append(s.ele == null ? "" : s.ele).append(':').append(s.val);
                sb.append(':').append(s.text == null ? "" : s.text.replace("\n", " ").replace("\t", " "));
            }
            sb.append('\n');
        }
        Writer w = new OutputStreamWriter(new FileOutputStream("/home/user/Doubao/chats/38449319190660098/cards-dump.txt"), "UTF-8");
        w.write(sb.toString());
        w.close();
    }
}
