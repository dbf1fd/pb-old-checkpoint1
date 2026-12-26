// BOT-AUTOKAI — shared read-only DOM probe (compiled into both BOT-AUTOKAI and BOT-AUTOKAI-Customer).
// Zero-Injection: read-only evaluation only.
namespace BotAutokai;

internal static class BotJs
{
    public const string ProbeAllJs = """
(function(){
  try{
    function vis(e){if(!e)return false;var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
    function rect(e){if(!e||!vis(e))return null;e.scrollIntoView({block:'center',behavior:'instant'});var b=e.getBoundingClientRect();return {x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)};}
    function txt(e){return e?(e.innerText||e.textContent||'').replace(/\s+/g,' ').trim():'';}
    var Q=function(s){return document.querySelector(s);};
    var rsBox=Q('.rs-box');
    var room=Q('[data-name=rrRoomWin]');
    var lobby=Q('[data-name=lbRoomWin]');
    var chan=Q('[data-name=ssServerWin]');
    var srv=Q('[data-name=ssServerSlot1]')||Q('[data-name=ssServerListWin]');
    var svPage=Q('.sv-page:not([hidden])')||Q('[data-act=create]');
    var pws=[].slice.call(document.querySelectorAll('input[type=password]')).filter(vis);
    var screen='unknown';
    if(vis(rsBox)) screen='create_dialog';
    else if(vis(room)) screen='room';
    else if(vis(lobby)) screen='lobby';
    else if(vis(chan)) screen='channel';
    else if(vis(srv)) screen='server';
    else if(vis(svPage)) screen='lobby';
    else if(pws.length) screen='login';
    else if(Q('canvas')) screen='match';

    var out={screen:screen,me:'',host:false,ready:false,players:0,title:'',chat:[],
      start:null,startDis:false,readyBtn:null,change:null,leave:null,close:null,vw:innerWidth,vh:innerHeight,
      locked:!!document.pointerLockElement,canvasC:null};
    (function(){
      var cs=[].slice.call(document.querySelectorAll('canvas')).filter(vis);
      var best=null,ba=0;
      for(var ci=0;ci<cs.length;ci++){var b=cs[ci].getBoundingClientRect();var a=b.width*b.height;if(a>ba){ba=a;best=b;}}
      if(best) out.canvasC={x:Math.round(best.left+best.width/2),y:Math.round(best.top+best.height/2)};
    })();

    if(screen==='create_dialog'){
      var x=rsBox.querySelector('button.rs-x[data-x]')||rsBox.querySelector('.rs-x');
      out.close=rect(x);
    }
    if(screen==='room'){
      out.title=txt(Q('[data-name=rrRoomCaption]'));
      var meQuery=(ME_JSON).toLowerCase();
      var nicks=[].slice.call(document.querySelectorAll('[data-name^="rrRedNickname"],[data-name^="rrBlueNickname"]'));
      for(var i=0;i<nicks.length;i++){
        var n=nicks[i]; if(!vis(n)) continue;
        var t=txt(n); if(!t) continue;
        out.players++;
        var nm=n.getAttribute('data-name')||'';
        var idx=(nm.match(/(\d+)$/)||[])[1]||'1';
        var side=nm.indexOf('rrRed')===0?'rrRed':'rrBlue';
        var st=txt(Q('[data-name="'+side+'State'+idx+'"]'));
        var mine=meQuery.length>0 && t.toLowerCase()===meQuery;
        if(mine){ out.me=t; out.host=/HOST|หัวห้อง/i.test(st); out.ready=/READY|พร้อม/i.test(st); }
      }
      var st1=Q('[data-name=rrStart]');
      out.start=rect(st1);
      if(st1){ out.startDis=(st1.getAttribute('aria-disabled')==='true' || st1.getAttribute('data-ui-state')==='3'); }
      var cands=[].slice.call(room.querySelectorAll('[data-name],[role=button],button')).filter(vis);
      for(var j=0;j<cands.length;j++){
        var c=cands[j]; var cn=(c.getAttribute('data-name')||'');
        if(/ready/i.test(cn) || (!/rrStart|rrLeave|rrChange/.test(cn) && /^(พร้อม|ready)$/i.test(txt(c)))){
          if(!out.readyBtn){ var rr=rect(c); if(rr) out.readyBtn=rr; }
        }
      }
      out.change=rect(Q('[data-name=rrChange]'));
      out.leave=rect(Q('[data-name=rrLeave]'));
    }
    var box=Q('[data-name=rrTextBox] .cx-lines')||Q('[data-name=lbTextBox] .cx-lines');
    if(box){
      var kids=box.children; var arr=[];
      for(var k=0;k<kids.length;k++){ var lt=txt(kids[k]); if(lt) arr.push(lt.slice(0,200)); }
      if(arr.length>40) arr=arr.slice(arr.length-40);
      out.chat=arr;
    }
    return JSON.stringify(out);
  }catch(e){return JSON.stringify({screen:'unknown',err:String(e),chat:[]});}
})()
""";
}
