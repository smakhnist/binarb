import json
import os


from web3 import Web3
import time
from time import sleep

private_key = '341886a5b3bcfffcb0aa10e538a2bb0e14e90b7edb17989036835c983a242b7f'
address = '0x446C8b04a4a374Dd714459310ADa286C2F83D0Bb'


nodes = ['wss://small-quiet-silence.bsc.quiknode.pro/8661d01a582267b0aef09a29921a3df0bb303f4a/',
         'https://nd-264-204-399.p2pify.com/16cf001da3d876dc7c0f3873cb5f2747',
         'https://rpc.ankr.com/bsc']

attempts = 3

abi_json = """
[{
    "inputs": [
      {
        "internalType": "uint256",
        "name": "amountOutMin",
        "type": "uint256"
      },
      {
        "internalType": "address[]",
        "name": "path",
        "type": "address[]"
      },
      {
        "internalType": "address",
        "name": "to",
        "type": "address"
      },
      {
        "internalType": "uint256",
        "name": "deadline",
        "type": "uint256"
      }
    ],
    "name": "swapExactETHForTokens",
    "outputs": [
      {
        "internalType": "uint256[]",
        "name": "amounts",
        "type": "uint256[]"
      }
    ],
    "stateMutability": "payable",
    "type": "function"
  }]
"""


def from_wei(n, decimals):
    return n / pow(10, decimals)

def to_wei(n, decimals):
    return int(n * pow(10, decimals))

nonce = None

for node in nodes:
    if node.startswith("http"):
        provider = Web3.HTTPProvider(node)
    elif node.startswith("ws"):
        provider = Web3.WebsocketProvider(node)
    else:
        raise ValueError("Invalide node url %s" % node)

    web3 = Web3(provider)
    account = web3.eth.account.privateKeyToAccount(private_key)
    if nonce is None:
        nonce = web3.eth.getTransactionCount(address, "pending")

    contract = web3.eth.contract(address=web3.toChecksumAddress('0x10ED43C718714eb63d5aA57B78B54704E256024E'), abi=abi_json)

    call = contract.functions.swapExactETHForTokens(to_wei(10, 18),
                                             ['0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c','0x0E09FaBB73Bd3Ade0a17ECC321fD13a19e81cE82'],
                                             address, 0)

    print('test node %s' % node)
    total_time = 0
    for i in range(0, attempts):
        start = time.time()
        tx = call.buildTransaction({'nonce':nonce, 'gas':600000, 'gasPrice':web3.toWei(5, 'gwei'), 'value':to_wei(0.01, 18)})
        nonce += 1
        signed_tx = account.sign_transaction(tx)
        try:
            hb = web3.eth.send_raw_transaction(signed_tx.rawTransaction)
            print('sended')
        except Exception as e:
            print(e)

        attempt_total = time.time() - start
        total_time += attempt_total
        print(attempt_total)

    print('avg time: %.5f seconds' % (total_time / attempts))







