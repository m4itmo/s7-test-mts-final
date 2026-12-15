import datetime, json, time, urllib.request, urllib.error
from pathlib import Path
BASE='http://127.0.0.1:39089'
ID='4fa6bb4a-eca4-438c-86dc-93558159a9ae'
OUT=Path(__file__).with_name('http.jsonl')
def req(label, path, user='alice', method='GET'):
    request=urllib.request.Request(BASE+path, method=method, headers={'Authorization':'Bearer student-'+user})
    try:
        response=urllib.request.urlopen(request,timeout=5)
    except urllib.error.HTTPError as e:
        response=e
    body=response.read().decode()
    entry={'time':datetime.datetime.now(datetime.timezone.utc).isoformat(),'label':label,'method':method,'path':path,'user':user,'status':response.status,'body':json.loads(body)}
    with OUT.open('a') as f: f.write(json.dumps(entry,ensure_ascii=False)+'\n')
    print(json.dumps(entry,ensure_ascii=False),flush=True)
for i in range(3):
    if i: time.sleep(15)
    req('round '+str(i+1)+' owner detail','/api/orders/'+ID)
    req('round '+str(i+1)+' owner repeat cancellation','/api/orders/'+ID+'/cancel',method='POST')
    req('round '+str(i+1)+' owner detail after repeat','/api/orders/'+ID)
    req('round '+str(i+1)+' foreign detail','/api/orders/'+ID,user='bob')
    req('round '+str(i+1)+' foreign cancellation','/api/orders/'+ID+'/cancel',user='bob',method='POST')
    req('round '+str(i+1)+' owner list','/api/orders')
