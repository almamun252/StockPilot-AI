"""Build a clean, isolated synthetic fixture; never reads a development database."""
from pathlib import Path
import subprocess,os,time,sqlite3,json,tempfile
from decimal import Decimal
root=Path(__file__).resolve().parents[2]
staging=root/'mobile-android/.seed-source';staging.mkdir(exist_ok=True)
fixture=Path(tempfile.mkdtemp(prefix='demo-',dir=staging))
(fixture/'backend-java').mkdir();(fixture/'backend-java/pom.xml').write_text('Synthetic mobile fixture marker');(fixture/'AGENTS.md').write_text('Synthetic mobile fixture root')
env=os.environ.copy();env.update(GEMINI_API_KEY='',STOCKPILOT_AI_ENABLED='false',STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED='false')
log=(fixture/'seed.log').open('w')
args=['java','-Dorg.sqlite.tmpdir='+str(root/'backend-java/.maven/tmp'),'-jar',str(root/'backend-java/target/stockpilot-core-0.3.0-SNAPSHOT-server.jar'),'--spring.profiles.active=dev,demo','--stockpilot.demo.enabled=true','--stockpilot.demo.project-root='+str(fixture),'--stockpilot.database.path='+str(fixture/'database/demo/stockpilot-demo.sqlite3'),'--stockpilot.bootstrap.enabled=true','--server.port=0']
process=subprocess.Popen(args,cwd=root,env=env,stdout=log,stderr=subprocess.STDOUT,creationflags=getattr(subprocess,'CREATE_NO_WINDOW',0))
try:
 for attempt in range(180):
  time.sleep(.5)
  if process.poll() is not None:raise RuntimeError('Isolated fixture initialization failed: '+str(fixture/'seed.log'))
  if 'Started StockPilotApplication' in (fixture/'seed.log').read_text(encoding='utf-8'):break
 else:raise RuntimeError('Isolated fixture initialization timed out')
 c=sqlite3.connect('file:'+str(fixture/'database/demo/stockpilot-demo.sqlite3')+'?mode=ro',uri=True);c.row_factory=sqlite3.Row
 def rows(table):return [dict(row) for row in c.execute('SELECT * FROM '+table)]
 def dec(value,scale):return None if value is None else str(Decimal(value)/(10**scale))
 def camel(key):
  parts=key.split('_');return parts[0]+''.join(p.title() for p in parts[1:])
 entities=[]
 def add(kind,row,data=None,owner=None,warehouse=None,parent=None):entities.append(dict(id=row['id'],kind=kind,owner=owner,warehouse=warehouse,parent=parent,data=data or row))
 users=rows('users')
 for user in users:
  user.pop('password_hash',None);user['displayName']=user.pop('display_name');user['authenticationVersion']=user.pop('authentication_version',0)
 for table,kind in [('product_categories','product-categories'),('products','products'),('warehouses','warehouses'),('storage_units','storage-units'),('market_locations','markets')]:
  for row in rows(table):
   data={**row,**{camel(k):v for k,v in row.items()}}
   if table=='products':
    data.update(minimumCelsius=dec(row['min_temperature_centi_c'],2),maximumCelsius=dec(row['max_temperature_centi_c'],2),requiresAirflow=bool(row['requires_airflow']),measurementUnit='KG',allowedStorageTypes=[r[0] for r in c.execute('SELECT storage_type FROM product_storage_types WHERE product_id=?',(row['id'],))])
   if table=='storage_units':data.update(capacityKg=dec(row['capacity_grams'],3),minimumCelsius=dec(row['min_temperature_centi_c'],2),maximumCelsius=dec(row['max_temperature_centi_c'],2),hasAirflow=bool(row['has_airflow']))
   data['active']=bool(row.get('active',1));add(kind,row,data,warehouse=row.get('warehouse_id'))
 for row in rows('storage_rates'):add('rates',row,{**row,**{camel(k):v for k,v in row.items()}})
 requests={row['id']:row for row in rows('storage_requests')};deposits={row['id']:row for row in rows('stock_deposits')};batches={row['id']:row for row in rows('storage_batches')}
 for row in requests.values():add('storage-requests',row,{**row,'productId':row['product_id'],'warehouseId':row['warehouse_id'],'ownerId':row['owner_id'],'quantityKg':dec(row['requested_grams'],3),'submittedAt':row['submitted_at']},row['owner_id'],row['warehouse_id'])
 for row in rows('intake_inspections'):
  request=requests[row['request_id']];add('inspections',row,{**row,'requestId':row['request_id'],'receivedKg':dec(row['received_grams'],3),'temperatureCelsius':dec(row['temperature_centi_c'],2),'inspectedAt':row['inspected_at']},request['owner_id'],request['warehouse_id'],row['request_id'])
 for row in batches.values():
  dep=deposits[row['deposit_id']];request=requests[dep['request_id']]
  data={**row,'requestId':request['id'],'productId':request['product_id'],'warehouseId':request['warehouse_id'],'ownerId':request['owner_id'],'unitId':row['storage_unit_id'],'rateId':row['rate_id'],'depositedAt':dep['deposited_at'],'remainingQuantityKg':dec(row['remaining_grams'],3),'originalKg':dec(dep['accepted_grams'],3),'remainingCostBdt':dec(dep['initial_cost_paisa']-sum(x['initial_cost_paisa'] for x in rows('stock_releases') if x['batch_id']==row['id']),2),'remainingStorageBdt':dec(max(0,sum(x['amount_paisa'] for x in rows('storage_charges') if x['batch_id']==row['id'])-sum(x['storage_cost_paisa'] for x in rows('stock_releases') if x['batch_id']==row['id'])),2),'initialCostBdt':dec(dep['initial_cost_paisa'],2),'expiresOn':row['expires_on'],'billedUntil':row['billed_until'],'status':'ACTIVE' if row['remaining_grams'] else 'EMPTY'}
  add('batches',row,data,request['owner_id'],request['warehouse_id'],row['storage_unit_id'])
 def batchScope(batch):
  req=requests[deposits[batches[batch]['deposit_id']]['request_id']];return req['owner_id'],req['warehouse_id']
 for table,kind in [('quality_inspections','quality'),('stock_movements','stock-movements'),('storage_request_events','request-events')]:
  if not c.execute('SELECT 1 FROM sqlite_schema WHERE name=?',(table,)).fetchone():continue
  for row in rows(table):
   if row.get('batch_id'):owner,wh=batchScope(row['batch_id']);parent=row['batch_id']
   else:req=requests[row['request_id']];owner,wh,parent=req['owner_id'],req['warehouse_id'],req['id']
   add(kind,row,{**row,**{camel(k):v for k,v in row.items()}},owner,wh,parent)
 for table,kind in [('personal_locations','locations'),('owned_inventory','owned'),('owned_conditions','conditions'),('owned_expenses','product-expenses'),('owned_sales','personal-sales'),('owned_movements','owned-movements'),('warehouse_expenses','warehouse-expenses'),('invoices','invoices'),('invoice_items','invoice-items'),('invoice_payments','payments'),('withdrawal_requests','withdrawals'),('stock_releases','releases'),('sales_transactions','sales'),('notifications','notifications'),('market_observations','observations'),('market_forecasts','forecasts'),('sale_intents','sale-intents')]:
  if not c.execute('SELECT 1 FROM sqlite_schema WHERE name=?',(table,)).fetchone():continue
  for row in rows(table):
   data={**row,**{camel(k):v for k,v in row.items()}}
   owner=row.get('owner_id');wh=row.get('warehouse_id');parent=None
   if table=='owned_inventory':
    parent=row.get('location_id') or row.get('unit_id');data.update(quantityKg=dec(row['remaining_grams'],3),remainingInvestmentBdt=dec(row['remaining_cost_paisa'],2))
   if table=='personal_locations':data.update(capacityKg=dec(row.get('capacity_grams'),3),temperatureCelsius=dec(row.get('temperature_centi'),2),humidityPercent=dec(row.get('humidity_centi'),2),dailyExpenseBdt=dec(row.get('daily_paisa'),2))
   if row.get('batch_id'):owner,wh=batchScope(row['batch_id']);parent=row['batch_id']
   if table.startswith('owned_') and 'stock_id' in row:
    source=c.execute('SELECT owner_id FROM owned_inventory WHERE id=?',(row['stock_id'],)).fetchone();owner=source[0];parent=row['stock_id']
   if 'invoice_id' in row:
    invoice=c.execute('SELECT owner_id,warehouse_id FROM invoices WHERE id=?',(row['invoice_id'],)).fetchone();owner,wh=invoice;parent=row['invoice_id']
   if table in ['market_observations','market_forecasts']:
    data.update(priceBdtPerKg=dec(row.get('price_micro_bdt'),6),predictedPriceBdtPerKg=dec(row.get('price_micro_bdt'),6))
   if table=='notifications':owner=row.get('user_id') or row.get('recipient_id') or owner
   if row.get('release_id'):
    rel=c.execute('SELECT batch_id FROM stock_releases WHERE id=?',(row['release_id'],)).fetchone();owner,wh=batchScope(rel[0]);parent=row['release_id']
   if table=='withdrawal_requests':data['quantityKg']=dec(row['quantity_grams'],3)
   if 'amount_paisa' in row:data['amountBdt']=dec(row['amount_paisa'],2)
   if 'revenue_paisa' in row:data['revenueBdt']=dec(row['revenue_paisa'],2)
   if 'profit_paisa' in row:data['profitBdt']=dec(row['profit_paisa'],2)
   add(kind,row,data,owner,wh,parent)
 seed=dict(initializedOn=rows('demo_seed')[0]['initialized_on'],users=users,entities=entities,assignments=rows('warehouse_assignments'),ownership=rows('warehouse_ownership'))
 target=root/'mobile-android/android/app/src/main/assets/stockpilot-demo.json';target.parent.mkdir(parents=True,exist_ok=True);target.write_text(json.dumps(seed,ensure_ascii=False,separators=(',',':')),encoding='utf-8');print('Exported synthetic fixture:',len(users),'accounts,',len(entities),'records')
finally:
 process.terminate();process.wait(timeout=20);log.close()
