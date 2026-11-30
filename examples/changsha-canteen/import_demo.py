"""Import the synthetic school-period fixture through normal loopback community APIs."""
import argparse
import csv
from decimal import Decimal
import getpass
import json
import os
from pathlib import Path
from urllib import error, parse, request
import uuid

HERE = Path(__file__).resolve().parent
PREFIX = '社区示例·长沙食堂·'
ALIAS = 'ce_changsha_school_v1'
FIELDS = ['city', 'district', 'school', 'issue_yuan', 'meals', 'meal_cost']
LABELS = ['城市', '区县', '学校', '食材领用成本（元）', '供餐人次', '单餐成本（元）']

class LocalOnly(request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise RuntimeError('网关返回了重定向，请直接填写本机网关地址。')

def run():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--gateway', required=True, help='http://127.0.0.1:网关端口')
    parser.add_argument('--user', default='admin')
    args = parser.parse_args()
    url = parse.urlsplit(args.gateway)
    if url.scheme != 'http' or url.hostname not in ('127.0.0.1', 'localhost', '::1') or url.username or url.password or url.path not in ('','/') or url.query or url.fragment:
        parser.error('仅支持本机隔离环境的 HTTP 网关。')
    base = args.gateway.rstrip('/')
    opener = request.build_opener(request.ProxyHandler({}), LocalOnly())
    bearer = os.getenv('WANFO_DEMO_TOKEN')
    def api(path, body=None, content_type='application/json'):
        payload = body if isinstance(body, bytes) else json.dumps(body).encode() if body is not None else None
        headers = {'Content-Type':content_type}
        if bearer: headers['Authorization']='Bearer '+bearer
        req = request.Request(base+path, data=payload, headers=headers)
        try:
            with opener.open(req, timeout=110) as response: result=json.load(response)
        except error.HTTPError as exc:
            raise RuntimeError(f'{path} 返回 HTTP {exc.code}') from None
        if result.get('code',200)!=200:
            raise RuntimeError(f'{path}: {result.get("msg","请求失败")}')
        return result.get('data', result)
    if not bearer:
        password = os.getenv('WANFO_DEMO_PASSWORD') or getpass.getpass('本地演示账号密码（不回显）: ')
        login = api('/auth/login', {'username':args.user,'password':password})
        bearer = login['access_token']
    api('/system/user/getInfo')
    def find(rows,name):
        matches=[r for r in rows if r.get('name')==name]
        if len(matches)>1: raise RuntimeError('示例同名对象不唯一：'+name)
        return matches[0] if matches else None
    def assert_rows(rows):
        def totals(group):
            cost=sum(Decimal(r['issue_yuan']) for r in group); meals=sum(int(r['meals']) for r in group)
            return cost,meals,round(cost/meals,2)
        county_rows=[r for r in rows if r['district']=='长沙县']
        school=[r for r in county_rows if r['school']=='长沙县01学校']
        if (len(rows), len(set(r['school'] for r in rows)), len(county_rows),len(school))!=(180,180,20,1):
            raise ValueError('学校粒度或范围错误')
        if (totals(rows)[2],totals(county_rows)[2],totals(school))!=(Decimal('8.04'),Decimal('7.99'),(Decimal('22959.30'),3045,Decimal('7.54'))):
            raise ValueError('独立预期不匹配')
    file=HERE/'schools.csv'
    with file.open(encoding='utf-8',newline='') as f:assert_rows(list(csv.DictReader(f)))
    source=find(api('/bi/datasource/list'),PREFIX+'模拟学校')
    if source and source.get('schemaName')!=ALIAS: raise RuntimeError('同名数据源标识不符')
    if not source:
        boundary='Wanfo'+uuid.uuid4().hex; parts=[]
        for key,value in [('name',PREFIX+'模拟学校'),('schemaName',ALIAS)]:
            parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode())
        parts.extend([f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="schools.csv"\r\nContent-Type: text/csv\r\n\r\n'.encode(),file.read_bytes(),f'\r\n--{boundary}--\r\n'.encode()])
        source=api('/bi/datasource/import/file',b''.join(parts),'multipart/form-data; boundary='+boundary)
    group=find(api('/bi/dataset/group/tree'),PREFIX+'案例') or api('/bi/dataset/group',{'name':PREFIX+'案例'})
    ds=find(api('/bi/dataset/list'),PREFIX+'学校期间汇总')
    if ds and ds.get('datasourceId')!=source['id']:raise RuntimeError('已有数据集指向不同数据源')
    if not ds:
        ds=api('/bi/dataset/table',{'name':PREFIX+'学校期间汇总','groupId':group['id'],'datasourceId':source['id'],'sourceCatalog':'snapshot','sourceTable':'data','fields':[{'name':n,'showName':label} for n,label in zip(FIELDS,LABELS)]})
    charts=api('/bi/chart/saved')
    def chart(name,kind,dims,metrics,filters=None,drill=None):
        title=PREFIX+name
        existing=find(charts,title)
        if existing:
            info=api('/bi/chart/saved/'+str(existing['id']))
            if info['definition']['query']['datasetId']!=ds['id']: raise RuntimeError('同名图表指向不同数据集')
            return existing['id']
        query={'datasetId':ds['id'],'dimensions':[{'field':k,'alias':k} for k in dims],
               'metrics':[{'field':k,'alias':a,'agg':agg} for k,a,agg in metrics],
               'filters':filters or [],'limit':200}
        definition={'schemaVersion':1,'name':title,'type':kind,'query':query,'style':{'showLabels':True,'showLegend':False,'palette':'ocean'}}
        if drill:definition['advanced']={'drillFields':drill}
        return api('/bi/chart/saved',{'definition':definition})['id']
    hierarchy=chart('市县校逐级供餐量','hbar',['city'],[('meals','供餐人次','SUM')],drill=['city','district','school'])
    detail=chart('长沙县学校账','table',['school'],[('issue_yuan','领用成本','SUM'),('meals','供餐人次','SUM'),('meal_cost','单餐成本','MAX')],[{'field':'district','op':'EQ','value':'长沙县'}])
    title=PREFIX+'校园食堂运行驾驶舱'
    board=find(api('/bi/dashboard'),title)
    if not board:
        definition={'schemaVersion':1,'name':title,'kind':'screen','layout':'absolute','scene':{'width':1440,'height':900,'fit':'contain'},
            'panels':[{'key':'title','componentType':'text','title':'长沙校园食堂运行驾驶舱','x':30,'y':20,'w':1380,'h':92,'content':{'text':'长沙校园食堂运行驾驶舱  |  2026.11.01 — 11.22  |  合成演示数据'},'style':{'fontSize':30,'textColor':'#21A9BA','showTitle':False}},
                      {'key':'hierarchy','componentType':'chart','title':'点击柱形逐层下钻：长沙市 → 区县 → 学校','chartId':hierarchy,'x':30,'y':145,'w':660,'h':665},
                      {'key':'school','componentType':'chart','title':'长沙县各校期间账 · 元 / 人次','chartId':detail,'x':725,'y':145,'w':680,'h':665}]}
        board=api('/bi/dashboard',{'definition':definition})
    draft=api(f'/bi/dashboard/{board["id"]}/draft')
    expected={'hierarchy':hierarchy,'school':detail}
    if any(expected.get(p['key'])!=p.get('chartId') for p in draft['definition']['panels'] if p['key'] in expected) or not set(expected).issubset({p['key'] for p in draft['definition']['panels']}):
        raise RuntimeError('同名大屏不匹配，停止发布')
    if not draft.get('published'):api(f'/bi/dashboard/{board["id"]}/publish',{'version':draft['version']})
    board_id=board['id']
    view=api(f'/bi/dashboard/{board_id}/view')
    def rows(panel,drill=None):
        payload=api(f'/bi/dashboard/{board_id}/panels/{panel}/data?revision={view["revision"]}',{'filters':{},'links':{},'drills':{panel:drill} if drill else {}})
        return payload['data']['rows']
    d1=[{'field':'city','value':'长沙市'}];d2=d1+[{'field':'district','value':'长沙县'}]
    observed=[rows('hierarchy',path) for path in (None,d1,d2)]
    if list(map(len,observed))!=[1,9,20] or int(observed[0][0]['供餐人次'])!=903750:
        raise RuntimeError('市县校下钻结果未通过')
    details=rows('school')
    sample=next((r for r in details if r.get('school')=='长沙县01学校'),None)
    if len(details)!=20 or not sample or Decimal(str(sample['单餐成本']))!=Decimal('7.54') or int(sample['供餐人次'])!=3045 or Decimal(str(sample['领用成本']))!=Decimal('22959.30'):raise RuntimeError('单校取数未通过')
    print(json.dumps({'dashboardId':board_id,'datasetId':ds['id'],'revision':view['revision'],'drillRows':[len(r) for r in observed],'schoolMeals':3045,'schoolCostPerMeal':7.54,'path':f'/bi-admin/dashboard-workspace/{board_id}/view'},ensure_ascii=False))
if __name__=='__main__':run()
