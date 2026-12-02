const $=id=>document.getElementById(id);
const records=JSON.parse(sessionStorage.getItem('seatsnap')||'{}');
let selected=Object.keys(records).at(-1), seats=[], busy=false;
function paint(){
  const seat=seats.find(s=>s.id===selected), saved=records[selected];
  const seconds=saved?Math.max(0,Math.ceil((Date.parse(saved.expires)-Date.now())/1000)):0;
  const confirmed=Boolean(saved?.reference);
  // A booked seat with an unacknowledged hold can retry a lost confirmation response.
  const canConfirm=saved&&!confirmed&&(seconds>0||seat?.status==='booked');
  $('selection').textContent=selected?'Seat '+selected:'Choose a seat';
  $('detail').textContent=confirmed?'Booking reference '+saved.reference:canConfirm?(seconds?'Hold remaining '+Math.floor(seconds/60)+':'+String(seconds%60).padStart(2,'0'):'Retry to retrieve your booking reference.'):seat?'Current status: '+seat.status:'Select a seat on the plan.';
  $('reserve').textContent=confirmed?'Confirmed':canConfirm?'Confirm booking':'Hold seat';
  $('reserve').disabled=busy||!seat||confirmed||(!canConfirm&&seat.status!=='available');
  $('reserve').dataset.action=canConfirm?'confirm':'hold';
  for(const b of $('map').children)b.setAttribute('aria-pressed',String(b.dataset.id===selected));
}
async function refresh(){
  const response=await fetch('/api/seats',{cache:'no-store'});
  if(!response.ok)throw Error('Seat map unavailable.');
  seats=await response.json();
  for(const seat of seats){
    let b=document.getElementById('seat-'+seat.id);
    if(!b){b=document.createElement('button');b.id='seat-'+seat.id;b.dataset.id=seat.id;
      b.onclick=()=>{if(!busy){selected=seat.id;$('notice').textContent='';paint();}};
      $('map').append(b);}
    b.className='seat '+seat.status;
    b.textContent=({available:'○',held:'◐',booked:'●'})[seat.status]+' '+seat.id;
    b.setAttribute('aria-label',seat.id+', '+seat.status);
  }
  paint();
}
$('reserve').onclick=async()=>{
  const id=selected, action=$('reserve').dataset.action;
  busy=true;paint();
  try{
    const headers=action==='confirm'?{'X-Hold-Token':records[id].token}:{};
    const r=await fetch('/api/seats/'+id+'/'+action,{method:'POST',headers});
    if(r.status===409){if(action==='confirm')delete records[id];throw Error('This hold is unavailable. Check the updated seat map.');}
    if(!r.ok)throw Error('Request failed. Please retry.');
    const value=await r.json();
    records[id]={...records[id],...value};
    $('notice').textContent=action==='confirm'?'Booking confirmed.':'Seat held for five minutes.';
  }catch(e){$('notice').textContent=e.message;}
  finally{sessionStorage.setItem('seatsnap',JSON.stringify(records));busy=false;paint();refresh().catch(()=>{});}
};
$('race').onclick=async()=>{
  $('race').disabled=true;$('result').textContent='Running 50 competing attempts…';
  try{
    const r=await fetch('/api/lab',{method:'POST'});
    if(!r.ok)throw Error(r.status===429?'Another test is running. Try again shortly.':'Test failed. Try again.');
    const v=await r.json();
    $('result').textContent=v.attempts+' attempts · '+v.winners+' successful · '+v.conflicts+' conflicts · '+v.storedHolds+' stored hold(s)';
  }catch(e){$('result').textContent=e.message;}finally{$('race').disabled=false;}
};
const sync=()=>refresh().catch(()=>{$('notice').textContent='Could not load the seat map. Reconnecting…';});
sync();setInterval(sync,4000);setInterval(paint,1000);
