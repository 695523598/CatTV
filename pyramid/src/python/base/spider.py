import re
import os
import json
import sys
import time
import requests
from lxml import etree
from abc import abstractmethod, ABCMeta
from importlib.util import spec_from_file_location, module_from_spec
from base.localProxy import Proxy

# ---- IPv4 优先解析（2026-12-31）----
# PY 蜘蛛源的 fetch/post/net.req 都走 Python requests + 系统解析，
# 不经过 Java 侧 OkHttp 的 DNS。系统解析把 IPv6 排前面时，用户网络/
# VPN 的 v6 路由不通，urllib3 逐个 v6 地址各等满连接超时，
# homeContent 在轮到 v4 前就被上层期限截断，首页分区加载失败。
# 这里只把 getaddrinfo 结果改成 IPv4 在前、v6 保留兜底，不删地址，
# 纯 v6 站点不受影响。幂等：重复 import 不叠加包装。
try:
    import socket as _socket
    if not getattr(_socket, "_cattv_ipv4_first", False):
        _orig_getaddrinfo = _socket.getaddrinfo

        def _ipv4_first_getaddrinfo(host, port, family=0, type=0, proto=0, flags=0):
            results = _orig_getaddrinfo(host, port, family, type, proto, flags)
            return sorted(results, key=lambda r: 0 if r[0] == _socket.AF_INET else 1)

        _socket.getaddrinfo = _ipv4_first_getaddrinfo
        _socket._cattv_ipv4_first = True
except Exception:
    pass

class Spider(metaclass=ABCMeta):
    _instance = None

    def __init__(self):
        self.extend = ''

    def __new__(cls, *args, **kwargs):
        if cls._instance:
            return cls._instance
        else:
            cls._instance = super().__new__(cls)
            return cls._instance

    @abstractmethod
    def init(self, extend=""):
        pass

    def homeContent(self, filter):
        pass

    def homeVideoContent(self):
        pass

    def categoryContent(self, tid, pg, filter, extend):
        pass

    def detailContent(self, ids):
        pass

    def searchContent(self, key, quick, pg="1"):
        pass

    def playerContent(self, flag, id, vipFlags):
        pass

    def liveContent(self, url):
        pass

    def localProxy(self, param):
        pass

    def isVideoFormat(self, url):
        pass

    def manualVideoCheck(self):
        pass

    def action(self, action):
        pass

    def destroy(self):
        pass

    def getName(self):
        pass

    def getDependence(self):
        return []

    def setExtendInfo(self, extend):
        self.extend = extend

    def loadSpider(self, name):
        return self.loadModule(name).Spider()

    def loadModule(self, name, fileName=None):
        if fileName:
            path = fileName
        else:
            # BugReview P3:原硬编码相对路径 "../plugin",Chaquopy 环境 CWD 不符必 FileNotFoundError;
            # 改为以当前文件为锚点的绝对路径(插件目录 = base/spider.py 同级上一层的 plugin/)
            baseDir = os.path.dirname(os.path.abspath(__file__))
            path = os.path.join(os.path.dirname(baseDir), 'plugin', f'{name}.py')
        # 2026-09-12:同 app.loadFromDisk —— 原 load_module() 在 CPython 3.12 已移除,
        # 且会复用同一 module 字典;改为每次加载新 module 对象并登记 sys.modules
        spec = spec_from_file_location(name, path)
        module = module_from_spec(spec)
        sys.modules[name] = module
        spec.loader.exec_module(module)
        return module

    def regStr(self, src, reg=None, group=1):
        if reg is None:
            return ''
        match = None
        try:
            match = re.search(reg, src)
        except Exception:
            pass
        if not match:
            try:
                match = re.search(src, reg)
            except Exception:
                pass
        return match.group(group) if match else ''

    def removeHtmlTags(self, src):
        clean = re.compile('<.*?>')
        return re.sub(clean, '', src)

    def cleanText(self, src):
        clean = re.sub('[\U0001F600-\U0001F64F\U0001F300-\U0001F5FF\U0001F680-\U0001F6FF\U0001F1E0-\U0001F1FF]', '',
                       src)
        return clean

    def fetch(self, url, headers=None, cookies=None, params=None, timeout=15, verify=True, stream=False,
              allow_redirects=True):
        rsp = requests.get(url, params=params, cookies=cookies, headers=headers, timeout=timeout, verify=verify,
                           stream=stream, allow_redirects=allow_redirects)
        rsp.encoding = 'utf-8'
        return rsp

    def _clean_header_value(self, value):
        cleaned = value.strip()
        if cleaned.startswith("<!DOCTYPE html>"):
            cleaned = "DefaultValue"  # 根据需求替换为合适的默认值
        return cleaned

    def post(self, url, data=None, headers=None, cookies=None, params=None, json=None, timeout=15, verify=True, stream=False, allow_redirects=True):
        # 如果 headers 不为 None，则对其进行预处理
        if headers:
            headers = {k: self._clean_header_value(v) for k, v in headers.items()}

        rsp = requests.post(url, params=params, data=data, json=json, cookies=cookies, headers=headers, timeout=timeout, verify=verify, stream=stream, allow_redirects=allow_redirects)
        rsp.encoding = 'utf-8'
        return rsp

    def postJson(self, url, json, headers=None, cookies=None):
        rsp = requests.post(url, json=json, headers=headers, cookies=cookies)
        rsp.encoding = 'utf-8'
        return rsp

    def html(self, content):
        return etree.HTML(content)

    def xpText(self, root, expr):
        ele = root.xpath(expr)
        if len(ele) == 0:
            return ''
        else:
            return ele[0]

    def str2json(self, content):
        return json.loads(content)

    def json2str(self, content):
        return json.dumps(content, ensure_ascii=False)

    def getProxyUrl(self, local=True):
        return f'{Proxy.getUrl(self,local)}?do=py'

    def log(self, msg):
        if isinstance(msg, dict) or isinstance(msg, list):
            print(json.dumps(msg, ensure_ascii=False))
        else:
            print(f'{msg}')

    def getCache(self, key):
        try:
            value = self.fetch(f'http://127.0.0.1:{Proxy.getPort(self)}/cache?do=get&key={key}', timeout=5).text
        except Exception:
            return None
        if len(value) > 0:
            if value.startswith('{') and value.endswith('}') or value.startswith('[') and value.endswith(']'):
                try:
                    value = json.loads(value)
                except Exception:
                    # BugReview P3:非法 JSON 原直接抛异常致爬虫静默失败;清理坏数据后按无缓存处理
                    self.delCache(key)
                    return None
                if type(value) == dict:
                    if 'expiresAt' not in value or value['expiresAt'] >= int(time.time()):
                        return value
                    else:
                        self.delCache(key)
                        return None
            return value
        else:
            return None

    def setCache(self, key, value):
        # BugReview P3:value 为 None 时 len(value) 抛 TypeError,先归一为空串
        if value is None:
            value = ''
        if type(value) in [int, float]:
            value = str(value)
        if len(value) > 0:
            if type(value) == dict or type(value) == list:
                value = json.dumps(value, ensure_ascii=False)
        r = self.post(f'http://127.0.0.1:{Proxy.getPort(self)}/cache?do=set&key={key}', data={"value": value}, timeout=5)
        return 'succeed' if r.status_code == 200 else 'failed'

    def delCache(self, key):
        r = self.fetch(f'http://127.0.0.1:{Proxy.getPort(self)}/cache?do=del&key={key}', timeout=5)
        return 'succeed' if r.status_code == 200 else 'failed'



# ---- FongMi net.req 兼容层（追加在文件末尾即可）----
class _Net:
    """FongMi net.req 兼容层。

    很多 FongMi Python 源用 self.net.req(url, options) 发请求，
    CatTV 原来没有这个 API，源一调用就 AttributeError，列表全空。
    这里用 requests.Session 实现同样的返回格式：
    {"code": 状态码, "content": 内容, "headers": 响应头, "error": 错误}
    options 支持 headers / timeout(毫秒) / method / data /
    postType(form|json) / buffer(3 时 content 返回 bytes)。
    Session 自带 cookie 管理，人机验证类站点靠它保持会话。
    """

    def __init__(self):
        self._session = requests.Session()

    def req(self, url, options=None):
        options = options or {}
        headers = options.get("headers") or {}
        timeout = options.get("timeout") or 15000
        try:
            timeout = max(1, int(timeout) / 1000)
        except Exception:
            timeout = 15
        method = str(options.get("method") or "GET").upper()
        data = options.get("data")
        kwargs = {"headers": headers, "timeout": timeout, "verify": False}
        if method == "POST":
            if options.get("postType") == "json":
                kwargs["json"] = data
            else:
                kwargs["data"] = data
        try:
            rsp = self._session.request(method, url, **kwargs)
            rsp.encoding = "utf-8"
            content = rsp.content if options.get("buffer") == 3 else rsp.text
            return {"code": rsp.status_code, "content": content,
                    "headers": dict(rsp.headers)}
        except Exception as e:
            return {"code": 0, "content": "", "headers": {},
                    "error": "%s: %s" % (type(e).__name__, e)}

    def getCookie(self, url):
        try:
            jar = self._session.cookies
            pairs = ["%s=%s" % (c.name, c.value) for c in jar]
            return "; ".join(pairs)
        except Exception:
            return ""

    def setCookie(self, url, cookie):
        try:
            from urllib.parse import urlsplit
            host = urlsplit(url).hostname or ""
            for part in str(cookie or "").split(";"):
                if "=" in part:
                    name, value = part.strip().split("=", 1)
                    if name.lower() in ("path", "expires", "max-age",
                                        "domain", "secure", "httponly"):
                        continue
                    self._session.cookies.set(name, value, domain=host)
        except Exception:
            pass


def _spider_net(self):
    net = self.__dict__.get("_net")
    if net is None:
        net = _Net()
        self.__dict__["_net"] = net
    return net


def _spider_proxy_url(self, param):
    if isinstance(param, dict) and param.get("url"):
        return param["url"]
    return ""


Spider.net = property(_spider_net)
Spider.proxyUrl = _spider_proxy_url
