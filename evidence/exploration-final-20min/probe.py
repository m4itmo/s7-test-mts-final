import json, time, urllib.request, urllib.error, datetime, uuid, os
E='/home/lol/study7/itmo-final-work/itmo-final/starter/evidence/exploration-final-20min'
base='http://127.0.0.1:18761'
log=open(E+'/api-timeline.jsonl','w',buffering=1)
def now(): return datetime.datetime.now(datetime.timezone.utc).isoformat()
def record(x): log.write(json.dumps(x,ensure_ascii=False)+'\n')
def req(label,method,path,body=None,who='alice',expected=None):
    global last
    gap=15-(time.monotonic()-last)
    if gap>0: time.sleep(gap)
    last=time.monotonic(); started=now(); headers={}
    if who is not None: headers['Authorization']='Bearer '+('student-'+who if who in ('alice','bob') else who)
    if body is not None: headers['Content-Type']='application/json'
    data=body if isinstance(body,bytes) else (json.dumps(body,ensure_ascii=False).encode() if body is not None else None)
    request=urllib.request.Request(base+path,data=data,headers=headers,method=method)
    try:
        with urllib.request.urlopen(request,timeout=5) as r: status=r.status; raw=r.read().decode()
    except urllib.error.HTTPError as e: status=e.code; raw=e.read().decode()
    except Exception as e: status=0; raw=repr(e)
    try: result=json.loads(raw)
    except Exception: result=raw
    record({'at':started,'label':label,'method':method,'path':path,'who':who,'body': body.decode(errors='replace') if isinstance(body,bytes) and len(body)<500 else (body if not isinstance(body,bytes) else '<%d bytes>'%len(body)),'status':status,'expected':expected,'status_match':status==expected if expected else None,'response':result})
    return status,result
last=0
record({'event':'start','at':now(),'monotonic':time.monotonic(),'pace_seconds':15,'description':'Автоматизированные раздельные запросы к одному экземпляру; интервалы между началом запросов не менее 15 секунд.'})
# У каждой проверки отдельная гипотеза или наблюдение состояния.
req('health без авторизации','GET','/api/health',who=None,expected=200)
req('список Алисы до API-сценариев','GET','/api/orders',expected=200)
req('список Бориса до API-сценариев','GET','/api/orders',who='bob',expected=200)
req('нет токена','GET','/api/orders',who=None,expected=401)
req('неизвестный токен','GET','/api/orders',who='invalid',expected=401)
req('чужой маршрут','GET','/api/missing',who=None,expected=404)
req('метод PUT','PUT','/api/orders',{},expected=405)
ids=[]
for q in range(1,6):
    _,r=req('создание количество %d'%q,'POST','/api/orders',{'title':'Граница '+str(q),'quantity':q},expected=201)
    ids.append(r.get('id') if isinstance(r,dict) else None)
for i in ids:
    req('чтение созданного заказа','GET','/api/orders/'+str(i),expected=200)
req('Борис не читает заказ Алисы','GET','/api/orders/'+str(ids[0]),who='bob',expected=403)
req('Борис не отменяет заказ Алисы','POST','/api/orders/'+str(ids[0])+'/cancel',who='bob',expected=403)
req('чужая отмена не изменила статус','GET','/api/orders/'+str(ids[0]),expected=200)
req('отмена своей записи','POST','/api/orders/'+str(ids[0])+'/cancel',expected=200)
req('повторная отмена','POST','/api/orders/'+str(ids[0])+'/cancel',expected=409)
req('статус после повторной отмены','GET','/api/orders/'+str(ids[0]),expected=200)
req('несуществующий UUID','GET','/api/orders/00000000-0000-0000-0000-000000000000',expected=404)
req('отмена несуществующего UUID','POST','/api/orders/00000000-0000-0000-0000-000000000000/cancel',expected=404)
invalid=[('пустое название',{'title':'','quantity':1}),('пробелы',{'title':'   ','quantity':1}),('ноль',{'title':'x','quantity':0}),('минус',{'title':'x','quantity':-1}),('шесть',{'title':'x','quantity':6}),('строка quantity',{'title':'x','quantity':'1'}),('дробь',{'title':'x','quantity':1.5}),('float единица',{'title':'x','quantity':1.0}),('null quantity',{'title':'x','quantity':None}),('нет quantity',{'title':'x'}),('нет title',{'quantity':1}),('null title',{'title':None,'quantity':1}),('числовой title',{'title':3,'quantity':1}),('boolean quantity',{'title':'x','quantity':True}),('массив вместо объекта',[]),('81 символ',{'title':'a'*81,'quantity':1}),('большое целое',{'title':'x','quantity':2147483648}),('отрицательное большое',{'title':'x','quantity':-2147483649})]
for label,body in invalid: req(label,'POST','/api/orders',body,expected=400)
for label,raw in [('пустое тело',b''),('оборванный JSON',b'{'),('два JSON',b'{"title":"x","quantity":1} {}'),('null JSON',b'null'),('не JSON',b'hello')]: req(label,'POST','/api/orders',raw,expected=400)
req('тело больше 16 KiB','POST','/api/orders',b'{"title":"'+b'x'*16385+b'","quantity":1}',expected=413)
for label,title in [('80 символов','a'*80),('обрезка пробелов','  тест  '),('unicode кириллица','Заказ ёж'),('HTML как текст','<img src=x onerror=alert(1)>'),('перевод строки','a\nb'),('табуляция вокруг','\tтовар\t'),('emoji','😀'),('кавычки','"\\')]:
    req(label,'POST','/api/orders',{'title':title,'quantity':1},expected=201)
req('список Алисы после недопустимых запросов','GET','/api/orders',expected=200)
req('список Бориса не содержит Алису','GET','/api/orders',who='bob',expected=200)
_,r=req('создание Бориса','POST','/api/orders',{'title':'Заказ Бориса','quantity':3},who='bob',expected=201)
bid=r.get('id') if isinstance(r,dict) else None
req('Алиса не читает Бориса','GET','/api/orders/'+str(bid),expected=403)
req('список Бориса после создания','GET','/api/orders',who='bob',expected=200)
req('Алиса не отменяет Бориса','POST','/api/orders/'+str(bid)+'/cancel',expected=403)
req('Борис видит NEW после чужой отмены','GET','/api/orders/'+str(bid),who='bob',expected=200)
req('Борис отменяет','POST','/api/orders/'+str(bid)+'/cancel',who='bob',expected=200)
req('Борис читает CANCELLED','GET','/api/orders/'+str(bid),who='bob',expected=200)
req('повтор Бориса','POST','/api/orders/'+str(bid)+'/cancel',who='bob',expected=409)
req('ошибочный ID','GET','/api/orders/not-a-uuid',expected=404)
req('вложенный неизвестный маршрут','GET','/api/orders/a/b',expected=404)
req('DELETE списка','DELETE','/api/orders',expected=405)
req('POST без авторизации','POST','/api/orders',{'title':'x','quantity':1},who=None,expected=401)
for label,body,expected in [('граница 79',{'title':'b'*79,'quantity':2},201),('79+пробелы',{'title':' '+'c'*79+' ','quantity':2},201),('80+пробелы',{'title':' '+'d'*80+' ','quantity':2},201),('81+пробелы',{'title':' '+'e'*81+' ','quantity':2},400),('единица со знаком плюс',b'{"title":"x","quantity":+1}',400),('ведущий ноль',b'{"title":"x","quantity":01}',400),('экспонента',b'{"title":"x","quantity":1e0}',400),('null тело',b'null',400),('пустой объект',{},400),('логическое тело',b'true',400),('пустой список',[],400),('пустая строка JSON',b'""',400)]:
    req(label,'POST','/api/orders',body,expected=expected)
req('GET списка после всех операций','GET','/api/orders',expected=200)
req('health после всех операций','GET','/api/health',who=None,expected=200)
record({'event':'end','at':now(),'monotonic':time.monotonic()})
