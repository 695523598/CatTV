#coding=utf-8
#!/usr/bin/python
import hashlib
import os
import re
import time
import requests
from importlib.util import spec_from_file_location, module_from_spec
from urllib import parse
import json
import sys
import crypto_protocol_dh
sys.dont_write_bytecode = True

PLUGIN_DOWNLOAD_TIMEOUT = 20
# 插件文件缓存新鲜期:期内冷创建直接用本地文件,不再每次全量下载(首访预算/坏源放大)。
# 过期才重新下载;下载失败保留旧文件继续用。6 小时为折中,源更新最迟 6 小时生效,
# 清 App 缓存可立即刷新。
PLUGIN_CACHE_TTL_SECONDS = 6 * 3600
# extend 为 .json URL 时的拉取超时(只填 extendJson,不替换原文,见 _setExtendJson)
EXTEND_JSON_FETCH_TIMEOUT = 5

def _hash8(text):
    return hashlib.sha256(str(text).encode('utf-8', 'ignore')).hexdigest()[:8]

def _stem(pathOrUrl):
    # 取文件名主干:去掉 query、目录与 .py 后缀(a.b.py -> a.b,不再截成 a 与 a.py 撞名)
    name = str(pathOrUrl).split('?')[0].split('#')[0].rstrip('/').split('/')[-1]
    if name.lower().endswith('.py'):
        name = name[:-3]
    return name or 'spider'

def _moduleName(stem, uniqueKey):
    # 模块名带唯一后缀防同名源在 sys.modules 互相覆盖;清洗成合法标识符
    base = re.sub(r'[^0-9a-zA-Z_]', '_', stem)
    if base == '' or base[0].isdigit():
        base = 'py_' + base
    return base + '_' + _hash8(uniqueKey)

def createFile(file_path):
    if os.path.exists(file_path) is False:
        os.makedirs(file_path)

def redirectResponse(tUrl, maxRedirects=5):
  # BugReview P3:重定向跟随加次数上限,防循环重定向触发 RecursionError
  rsp = requests.get(tUrl, allow_redirects=False, verify=False, timeout=PLUGIN_DOWNLOAD_TIMEOUT)
  if 'Location' in rsp.headers and maxRedirects > 0:
    # 相对 Location 需拼回原 URL,否则 requests 直接报错
    return redirectResponse(parse.urljoin(tUrl, rsp.headers['Location']), maxRedirects - 1)
  else:
    return rsp

def downloadFile(name,url):
    # 返回是否下载成功;校验状态码与非空,写临时文件再原子替换,
    # 失败(404/错误页/断网)不覆盖已有的可用旧文件。
    tmpName = name + '.tmp'
    try:
        rsp = redirectResponse(url)
        if rsp.status_code != 200 or not rsp.content:
            print(name + ' =======================================> http ' + str(rsp.status_code))
            print(url)
            return False
        with open(tmpName,'wb') as f:
            f.write(rsp.content)
        os.replace(tmpName, name)
        print(url)
        return True
    except Exception:
        print(name + ' =======================================> error')
        print(url)
        try:
            if os.path.exists(tmpName):
                os.remove(tmpName)
        except Exception:
            pass
        return False

def downloadPlugin(basePath,url):
    createFile(basePath)
    stem = _stem(url)
    # 落盘名/登记名带 URL 哈希:同名 .py 不同 URL(或不同 extend query)不再互相覆盖
    unique = stem + '_' + _hash8(url)
    pyName = ''
    if url.startswith('file://'):
        pyName = url.replace('file://','')
    else:
        pyName = basePath + unique + '.py'
        fresh = False
        try:
            fresh = os.path.isfile(pyName) and os.path.getsize(pyName) > 0 \
                and (time.time() - os.path.getmtime(pyName)) < PLUGIN_CACHE_TTL_SECONDS
        except Exception:
            fresh = False
        if not fresh:
            downloadFile(pyName,url)
    sPath = gParam['SpiderPath']
    sPath[unique] = pyName
    # 纯名别名保留给 getDependence 按名查找(依赖解析天生按名,后登记者为准);
    # 主源实例身份走 unique/模块唯一名,不受别名覆盖影响。
    sPath[stem] = pyName
    sParam = gParam['SpiderParam']
    paramList = parse.parse_qs(parse.urlparse(url).query).get('extend')
    if paramList == None:
        paramList = ['']
    sParam[unique] = paramList[0]
    sParam[stem] = paramList[0]
    return pyName

def registerPluginAlias(alias,fileName):
    if alias == None or alias == '':
        return
    stem = _stem(fileName)
    sPath = gParam['SpiderPath']
    sPath[alias] = fileName
    sParam = gParam['SpiderParam']
    sParam[alias] = sParam[stem] if stem in sParam.keys() else ''

def loadFromDisk(fileName, uniqueKey=''):
    stem = _stem(fileName)
    spList = gParam['SpiderList']
    # 2026-09-12 改用 PEP 451 加载。原 SourceFileLoader(...).load_module() 有两个问题:
    #   ① 该 API 在 CPython 3.12 已被移除(Chaquopy 可用 3.10~3.14,一旦升版本 Python 源会全线加载失败);
    #   ② 它会复用 sys.modules 里同一个 module 字典并重执行源码 —— 同文件被多源引用时模块级全局状态互相覆盖。
    # 现在每次加载都得到全新的 module 对象(命名空间隔离),并登记进 sys.modules 以保留 `import <名字>` 语义。
    # 模块名再带 (文件路径+调用方唯一键) 哈希:同文件不同 ext/不同站点也不串模块全局状态。
    name = _moduleName(stem, str(fileName) + '|' + str(uniqueKey))
    spec = spec_from_file_location(name, fileName)
    module = module_from_spec(spec)
    sys.modules[name] = module
    try:
        spec.loader.exec_module(module)
        sp = module.Spider()
    except Exception:
        # 加载失败清掉半成品模块登记,避免后续 import 拿到残缺模块
        if sys.modules.get(name) is module:
            del sys.modules[name]
        raise
    spList[name] = sp
    # 纯名别名只登记第一个,供 getDependence 按名复用,不让后加载的同名源顶掉
    if stem not in spList:
        spList[stem] = sp
    return sp

def str2json(content):
    return json.loads(content)

def _safeJson(content, fallback):
    # 入参 JSON 坏掉时给兜底值,不让整次调用崩掉
    try:
        if content is None or content == '':
            return fallback
        return json.loads(content)
    except Exception:
        return fallback

def getDependenceList(ru):
    get_dependence = getattr(ru, 'getDependence', None)
    if callable(get_dependence):
        result = get_dependence()
        return result if result is not None else []
    return []

def setExtendInfo(ru, extend):
    setter = getattr(ru, 'setExtendInfo', None)
    if callable(setter):
        setter(extend)
    else:
        setattr(ru, 'extend', extend)

_extendJsonCache = {}

def _parseExtendJson(extend):
    # extend 口径统一(增量,不改存量语义):原文照旧进 self.extend/init 入参;
    # 另解析一份 extendJson:原文是 JSON 对象/数组字符串时直接解析;
    # 原文是 .json 结尾的 http(s) URL 时拉取解析(带缓存/短超时)。
    # 非 .json 的 URL 不拉取——很多源的 ext 本身就是站点地址,替换掉会破坏存量源。
    if isinstance(extend, (dict, list)):
        return extend
    if not isinstance(extend, str):
        return None
    text = extend.strip()
    if text == '':
        return None
    if text[0] in '{[':
        try:
            return json.loads(text)
        except Exception:
            return None
    if text.startswith(('http://', 'https://')):
        path = parse.urlparse(text).path.lower()
        if not path.endswith('.json'):
            return None
        if text in _extendJsonCache:
            return _extendJsonCache[text]
        try:
            rsp = requests.get(text, verify=False, timeout=EXTEND_JSON_FETCH_TIMEOUT)
            if rsp.status_code == 200 and rsp.content:
                parsed = json.loads(rsp.content.decode('utf-8', 'ignore'))
                if isinstance(parsed, (dict, list)):
                    _extendJsonCache[text] = parsed
                    return parsed
        except Exception:
            pass
    return None

def _setExtendJson(ru, extend):
    try:
        setattr(ru, 'extendRaw', extend)
    except Exception:
        pass
    try:
        setattr(ru, 'extendJson', _parseExtendJson(extend))
    except Exception:
        pass

gParam = {
    "SpiderList":{},
    "SpiderPath":{},
    "SpiderParam":{}
}

def getDependence(ru):
    return getDependenceList(ru)

def getName(ru):
    result = ru.getName()
    return result

def init(ru,extend):
    spoList = []
    spList = gParam['SpiderList']
    sPath = gParam['SpiderPath']
    sParam = gParam['SpiderParam']
    for key in getDependenceList(ru):
        sp = None
        if key in spList.keys():
            sp = spList[key]
        elif key in sPath.keys():
            sp = loadFromDisk(sPath[key])
        if sp != None:
            setExtendInfo(sp, sParam[key])
            _setExtendJson(sp, sParam[key])
            spoList.append(sp)
    setExtendInfo(ru, extend)
    _setExtendJson(ru, extend)
    ru.init(spoList if len(spoList) > 0 else extend)

# ---------- 返回值归一化 + vod 别名/异型强转(只作用于 PY 链路) ----------

# 短别名 -> vod_* 全名(list 条目内;已有全名时不覆盖)
_VOD_ALIASES = {
    'id': 'vod_id', 'name': 'vod_name', 'pic': 'vod_pic',
    'remarks': 'vod_remarks', 'year': 'vod_year', 'actor': 'vod_actor',
    'director': 'vod_director', 'area': 'vod_area', 'lang': 'vod_lang',
    'type': 'vod_type', 'content': 'vod_content', 'score': 'vod_score',
    'state': 'vod_state', 'tag': 'vod_tag', 'sub': 'vod_sub',
    'author': 'vod_author', 'play_from': 'vod_play_from',
    'play_url': 'vod_play_url', 'time': 'vod_time',
}
# 应为字符串的 vod 字段(异型时逐字段强转,不拖死整表)
_VOD_STR_FIELDS = (
    'vod_id', 'vod_name', 'vod_pic', 'vod_remarks', 'vod_year', 'vod_actor',
    'vod_director', 'vod_area', 'vod_lang', 'vod_type', 'vod_content',
    'vod_score', 'vod_state', 'vod_tag', 'vod_sub', 'vod_author',
    'vod_play_from', 'vod_play_url', 'vod_time', 'vod_en', 'vod_letter',
)

def _toStr(value):
    if value is None:
        return ''
    if isinstance(value, str):
        return value
    if isinstance(value, bool):
        return '1' if value else '0'
    if isinstance(value, (list, tuple)):
        parts = [_toStr(v) for v in value if v is not None and _toStr(v) != '']
        return parts[0] if parts else ''
    if isinstance(value, bytes):
        return value.decode('utf-8', 'ignore')
    return str(value)

def _toPlayUrl(value):
    # play_url 异型为数组:元素含 '#' 视为多播放源组用 '$$$' 拼,否则视为选集用 '#' 拼
    if isinstance(value, (list, tuple)):
        parts = [_toStr(v) for v in value if v is not None and _toStr(v) != '']
        if not parts:
            return ''
        sep = '$$$' if any('#' in p for p in parts) else '#'
        return sep.join(parts)
    return _toStr(value)

def _toInt(value, default=None):
    if isinstance(value, bool):
        return 1 if value else 0
    if isinstance(value, int):
        return value
    if isinstance(value, float):
        return int(value)
    if isinstance(value, str):
        text = value.strip()
        try:
            return int(text)
        except Exception:
            try:
                return int(float(text))
            except Exception:
                return default
    return default

def _normalizeVod(item):
    if not isinstance(item, dict):
        return item
    item = dict(item)  # 浅拷贝,不改 Spider 自己缓存复用的 dict
    for short, full in _VOD_ALIASES.items():
        if full not in item and short in item:
            item[full] = item[short]
    for field in _VOD_STR_FIELDS:
        if field in item and not isinstance(item[field], str):
            item[field] = _toPlayUrl(item[field]) if field == 'vod_play_url' else _toStr(item[field])
    return item

def _normalizeResult(result):
    if not isinstance(result, dict):
        return result
    result = dict(result)
    # 分页字段强转(字符串数字等)
    for field in ('page', 'pagecount', 'total', 'limit'):
        if field in result:
            coerced = _toInt(result[field])
            if coerced is None:
                del result[field]
            else:
                result[field] = coerced
    # 分类条目别名 id/name -> type_id/type_name,type_id 强转字符串
    classes = result.get('class')
    if isinstance(classes, list):
        classes = [dict(c) if isinstance(c, dict) else c for c in classes]
        result['class'] = classes
        for item in classes:
            if isinstance(item, dict):
                if 'type_id' not in item and 'id' in item:
                    item['type_id'] = item['id']
                if 'type_name' not in item and 'name' in item:
                    item['type_name'] = item['name']
                if 'type_id' in item and not isinstance(item['type_id'], str):
                    item['type_id'] = _toStr(item['type_id'])
                if 'type_name' in item and not isinstance(item['type_name'], str):
                    item['type_name'] = _toStr(item['type_name'])
    # vod 列表逐条归一化,单条异型不拖死整页
    vods = result.get('list')
    if isinstance(vods, list):
        result['list'] = [_normalizeVod(v) for v in vods]
        # pagecount 缺失/为 0 时兜底,避免只能看第一页:
        # 有 total+limit 按总数算;否则本页满员(limit 或 >=20 条)按至少还有一页
        if vods and not result.get('pagecount'):
            page = result.get('page') or 1
            total = result.get('total') or 0
            limit = result.get('limit') or 0
            if total > 0 and limit > 0:
                result['pagecount'] = max(page, (total + limit - 1) // limit)
            elif (limit > 0 and len(vods) >= limit) or (limit == 0 and len(vods) >= 20):
                result['pagecount'] = page + 1
            else:
                result['pagecount'] = page
    # 播放结果异型强转
    if 'url' in result and isinstance(result['url'], (list, tuple)):
        result['url'] = _toStr(result['url'])
    if 'parse' in result and not isinstance(result['parse'], int):
        coerced = _toInt(result['parse'])
        if coerced is not None:
            result['parse'] = coerced
    header = result.get('header')
    if isinstance(header, dict):
        for k in list(header.keys()):
            if not isinstance(header[k], str):
                header[k] = _toStr(header[k])
    return result

def _jsonDefault(value):
    # 不可序列化值兜底,不让整页因一个 bytes/set/日期对象空白
    if isinstance(value, bytes):
        return value.decode('utf-8', 'ignore')
    if isinstance(value, (set, frozenset)):
        return list(value)
    return str(value)

def _dump(result):
    # 统一出口:str 先试解析(已序列化 JSON 不再二次编码,解析后同样做归一化),
    # 非 JSON 字符串原样透传;None -> {};dict/list 归一化后 dumps 并兜底不可序列化值。
    if result is None:
        return '{}'
    if isinstance(result, str):
        text = result.strip()
        if text == '':
            return '{}'
        if text[0] in '{[':
            try:
                result = json.loads(text)
            except Exception:
                return result
        else:
            return result
    if isinstance(result, bytes):
        return result.decode('utf-8', 'ignore')
    try:
        return json.dumps(_normalizeResult(result), ensure_ascii=False, default=_jsonDefault)
    except Exception:
        try:
            return json.dumps(result, ensure_ascii=False, default=_jsonDefault)
        except Exception:
            return '{}'

def homeContent(ru,filter):
    return _dump(ru.homeContent(filter))

def homeVideoContent(ru):
    return _dump(ru.homeVideoContent())

def categoryContent(ru,tid, pg, filter, extend):
    # extend 口径与 init 对齐说明:category 的 extend 是筛选参数(Kotlin 传 JSON 对象字符串),
    # 解析成 dict 传入(存量行为不变);坏 JSON 给 {} 不崩。站点 extend 见 self.extend/extendJson。
    return _dump(ru.categoryContent(tid, pg, filter, _safeJson(extend, {})))

def detailContent(ru,array):
    ids = _safeJson(array, [])
    if not isinstance(ids, list):
        ids = [ids]
    return _dump(ru.detailContent(ids))

def playerContent(ru,flag,id,vipFlags):
    flags = _safeJson(vipFlags, [])
    if not isinstance(flags, list):
        flags = [flags]
    return _dump(ru.playerContent(flag,id,flags))

def liveContent(ru,url):
    # 原先原样返回 dict 时 Kotlin 侧拿到 Python repr(单引号)非合法 JSON;统一走 _dump,
    # 返回纯文本(m3u8 等)时 _dump 原样透传,不改变文本型直播源行为。
    return _dump(ru.liveContent(url))

def searchContent(ru,key,quick):
    return _dump(ru.searchContent(key,quick))

def localProxy(ru,param):
    result = ru.localProxy(_safeJson(param, {}))
    return result

def destroy(ru):
    ru.destroy()

def run():
    pass

if __name__ == '__main__':
    run()
