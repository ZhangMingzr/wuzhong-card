import socket, threading, time
srv=socket.socket(); srv.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
srv.bind(("127.0.0.1",18830)); srv.listen(1)
print("listening",flush=True)
c,addr=srv.accept()
print("connected",addr,flush=True)
c.settimeout(3)
try:
    while True:
        d=c.recv(4096)
        if not d: break
        print("RECV",d.hex(),flush=True)
        # fake CONNACK after first packet
        if d[0]==0x10:
            c.sendall(bytes([0x20,0x02,0x00,0x00]))
except Exception as e:
    print("done",e,flush=True)
c.close()
