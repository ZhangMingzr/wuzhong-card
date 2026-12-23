import socket, struct, threading, json, time, random, sys

HOST="broker.emqx.io"; PORT=1883
CODE="diag%06d" % random.randint(0,999999)
TOPIC="wzc/v1/room/"+CODE

def mstr(s):
    b=s.encode(); return struct.pack('>H',len(b))+b

def rem(n):
    out=b''
    while True:
        d=n%128; n//=128
        if n>0: d|=128
        out+=bytes([d])
        if n==0: break
    return out

def packet(flags, payload):
    return bytes([flags])+rem(len(payload))+payload

class Cli:
    def __init__(self, cid, will=None):
        self.cid=cid; self.events=[]; self.alive=True
        self.s=socket.create_connection((HOST,PORT),5)
        var=mstr("MQTT")+bytes([4,0x02,0,20])+mstr(cid)
        if will:
            var+=mstr(will[0])+mstr(will[1]); var=bytes([4,0x06])+var[1:]
        self.s.sendall(packet(0x10,var))
        self._read_ack()
        self.lock=threading.Lock()
    def _read_ack(self):
        b1=self.s.recv(1); n=self._rl(); ack=self._read(n)
        assert len(ack)>=2 and ack[1]==0, ack
    def _rl(self):
        mult=1; val=0
        while True:
            d=self.s.recv(1)[0]; val+=(d&127)*mult; mult*=128
            if not (d&128): break
        return val
    def _read(self,n):
        buf=b''
        while len(buf)<n:
            r=self.s.recv(n-len(buf));
            if not r: break
            buf+=r
        return buf
    def subscribe(self,topic):
        p=struct.pack('>H',1)+mstr(topic)+bytes([0])
        self.s.sendall(packet(0x82,p))
    def publish(self,topic,payload,retain=False):
        p=mstr(topic)+payload.encode()
        flags=0x31 if retain else 0x30
        self.s.sendall(packet(flags,p))
    def reader_loop(self):
        while self.alive:
            try:
                b1=self.s.recv(1)
                if not b1: break
                if (b1[0]>>4)!=3: continue
                n=self._rl(); body=self._read(n)
                tlen=struct.unpack('>H',body[:2])[0]; pos=2
                topic=body[pos:pos+tlen].decode(); pos+=tlen
                payload=body[pos:].decode()
                self.events.append((topic,payload))
            except Exception as e:
                break

h=Cli("diag-host")
h.subscribe(TOPIC)
g=Cli("diag-guest")
g.subscribe(TOPIC)
threading.Thread(target=h.reader_loop,daemon=True).start()
threading.Thread(target=g.reader_loop,daemon=True).start()
time.sleep(0.5)

g.publish(TOPIC, json.dumps({"t":"join","c":"diag-guest","name":"访客"}))
time.sleep(1.0)
print("HOST events after join:", h.events)
# host acts on join
joined=[e for e in h.events if json.loads(e[1]).get("t")=="join"]
if joined:
    gcid=json.loads(joined[0][1])["c"]
    w={"t":"welcome","to":gcid,"slot":1,"roster":"[{\"s\":0},{\"s\":1}]"}
    h.publish(TOPIC, json.dumps(w))
    time.sleep(1.0)
print("GUEST events after welcome:", g.events)
wel=[e for e in g.events if json.loads(e[1]).get("t")=="welcome"]
print("WELCOME_OK" if wel and json.loads(wel[0][1])["to"]=="diag-guest" else "WELCOME_MISSING")
h.alive=g.alive=False
