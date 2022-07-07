import threading
from concurrent.futures.thread import ThreadPoolExecutor
import pandas as pd
from web3 import Web3
import time
import urllib.parse

nodes = ['wss://ws-nd-264-204-399.p2pify.com/16cf001da3d876dc7c0f3873cb5f2747',
         'wss://small-quiet-silence.bsc.quiknode.pro/8661d01a582267b0aef09a29921a3df0bb303f4a/']




if len(nodes) != 2:
    raise Exception("only 2 nodes can be compared")

pool = ThreadPoolExecutor(max_workers=len(nodes))

lock = threading.Lock()




def subscribe_blocks(web3, node_name):
    latest_block_filter = web3.eth.filter("latest")
    while True:
        try:
            new_entries = latest_block_filter.get_new_entries()
        except Exception as e:
            print("(%s)Error while get new entries %s" % (node_name, e))
        else:
            for entry in new_entries:
                h = entry.hex()
                with lock:
                    if not h in latest_blocks:
                        latest_blocks[h] = {}
                    latest_blocks[h][node_name] = time.time()
                #print(latest_blocks)



latest_blocks = {}


for node in nodes:
    if node.startswith("http"):
        provider = Web3.HTTPProvider(node)
    elif node.startswith("ws"):
        provider = Web3.WebsocketProvider(node)
    else:
        raise ValueError("Invalide node url %s" % node)

    node_name = urllib.parse.urlparse(node).netloc

    web3 = Web3(provider)
    pool.submit(subscribe_blocks, web3, node_name)



## calculate avg diff every 5 seconds
while True:
    print(pd.DataFrame(latest_blocks).T.dropna().T.diff(axis=0).dropna().mean(axis=1))
    time.sleep(5)
