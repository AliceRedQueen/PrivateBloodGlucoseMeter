import ctypes, ctypes.util, sys

CRY = r"C:\Program Files\Git\mingw64\bin\libcrypto-3-x64.dll"
SSL = r"C:\Program Files\Git\mingw64\bin\libssl-3-x64.dll"
ctypes.cdll.LoadLibrary(CRY)
ctypes.cdll.LoadLibrary(SSL)

_orig = ctypes.util.find_library
def find_library(name):
    # OpenSSL 3 moved BN_*/EC_* into libcrypto; python-bitcoinlib looks them up on
    # whatever find_library('ssl') returns, so hand it libcrypto.
    if name in ('ssl', 'crypto', 'eay32', 'libeay32'):
        return CRY
    return _orig(name)
ctypes.util.find_library = find_library

from otsclient.ots import main
sys.argv = ['ots'] + sys.argv[1:]
main()
