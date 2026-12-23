import socket, threading, sys
up=socket.socket(); up.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
up.bind(("127.0.0.1",18831)); up.listen(1)
print("relay ready",flush=True)
c,_=up.accept()
b=socket.create_connection(("broker.emqx.io",1883),5)
def pipe(a,b,tag):
    try:
        while True:
            d=a.recv(4096)
            if not d: break
            print(tag,d.hex(),flush=True)
            b.sendall(d)
    except Exception as e:
        print(tag,"err",e,flush=True)
threading.Thread(target=pipe,args=(c,b,"C->B")).start()
threading.Thread(target=pipe,args=(b,c,"B->C")).start()
