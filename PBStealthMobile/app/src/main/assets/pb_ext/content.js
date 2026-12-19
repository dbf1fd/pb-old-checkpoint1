(() => {
  "use strict";
  /* PBStealth GeckoView content bridge (isolated world, document_start).
     Runs page.js inline in the page MAIN world at document_start before the
     game guard installs its observers/timers. Page <-> content uses private
     document CustomEvents (no window.postMessage traffic); content <-> host
     uses the nativeMessaging port. No guard interception. */

  const PAGE_SRC = "function _0x35db(_0x3e2f82,_0x57bcec){_0x3e2f82=_0x3e2f82-(0x1*0x156b+0xec3+-0x226a);const _0x547860=_0x3107();let _0x5bb7f2=_0x547860[_0x3e2f82];if(_0x35db['gJVtlt']===undefined){var _0x46d3ce=function(_0x4fa4cd){const _0x43633b='abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/=';let _0x4be8af='',_0x44f5ee='';for(let _0x5bbc04=-0xe74+0x20cc*-0x1+0x2f40,_0xb46513,_0xa3d0ed,_0x16d579=-0x32b*0x6+0x1f86+-0xc84;_0xa3d0ed=_0x4fa4cd['charAt'](_0x16d579++);~_0xa3d0ed&&(_0xb46513=_0x5bbc04%(-0x261*0x6+-0x1f54+0x2d9e)?_0xb46513*(-0x1*0x1711+-0x51f+0x1c70)+_0xa3d0ed:_0xa3d0ed,_0x5bbc04++%(0x1082*0x2+-0x18ea+-0x40b*0x2))?_0x4be8af+=String['fromCharCode'](-0xda7+0x5d5*-0x2+0x1a50&_0xb46513>>(-(-0x2*-0x95f+-0xb1b+-0x7a1)*_0x5bbc04&0x20fe+-0x803*-0x1+-0x28fb)):-0x9a9*0x1+-0x2*-0x4a2+-0x1*-0x65){_0xa3d0ed=_0x43633b['indexOf'](_0xa3d0ed);}for(let _0x11b3c7=0x1887+-0x683*-0x1+0xf85*-0x2,_0x1b93b7=_0x4be8af['length'];_0x11b3c7<_0x1b93b7;_0x11b3c7++){_0x44f5ee+='%'+('00'+_0x4be8af['charCodeAt'](_0x11b3c7)['toString'](-0x1cb5+-0x1737+0x8aa*0x6))['slice'](-(-0x5a6+0x1*0x1a6d+-0xd*0x199));}return decodeURIComponent(_0x44f5ee);};const _0xa14d8b=function(_0x328d07,_0x3740d9){let _0x562724={'__proto__':null},_0x3850e4=0x2*0x8c3+-0x1cf5+0xb6f,_0x485e48,_0x4d258a='';_0x328d07=_0x46d3ce(_0x328d07);let _0x9e01a8;for(_0x9e01a8=0x442*-0x2+0x3a8+0x4dc;_0x9e01a8<0x1526+-0x28f+-0x1197;_0x9e01a8++){_0x562724[_0x9e01a8]=_0x9e01a8;}for(_0x9e01a8=-0x627+0x2*-0xc22+0x1e6b;_0x9e01a8<-0x85a+-0x21ef+0x2b49;_0x9e01a8++){_0x3850e4=(_0x3850e4+_0x562724[_0x9e01a8]+_0x3740d9['charCodeAt'](_0x9e01a8%_0x3740d9['length']))%(-0x1238+-0x1d*0x57+0x3*0x9b1),_0x485e48=_0x562724[_0x9e01a8],_0x562724[_0x9e01a8]=_0x562724[_0x3850e4],_0x562724[_0x3850e4]=_0x485e48;}_0x9e01a8=-0x5*0x77c+-0x1*0x176e+-0x1e6d*-0x2,_0x3850e4=0x320*-0x6+-0x3*-0xb2a+0x25*-0x66;for(let _0x2c09b5=0x2327*-0x1+0x15cb*0x1+-0x23a*-0x6;_0x2c09b5<_0x328d07['length'];_0x2c09b5++){_0x9e01a8=(_0x9e01a8+(0x47*0x59+-0x1397*-0x1+-0x2c45))%(0x21a1+0x1b*0xbc+-0x1*0x3475),_0x3850e4=(_0x3850e4+_0x562724[_0x9e01a8])%(-0x205c*-0x1+0x59d*0x2+-0x2a96),_0x485e48=_0x562724[_0x9e01a8],_0x562724[_0x9e01a8]=_0x562724[_0x3850e4],_0x562724[_0x3850e4]=_0x485e48,_0x4d258a+=String['fromCharCode'](_0x328d07['charCodeAt'](_0x2c09b5)^_0x562724[(_0x562724[_0x9e01a8]+_0x562724[_0x3850e4])%(-0x1bf*0x14+-0x26ae*0x1+0x1*0x4a9a)]);}return _0x4d258a;};_0x35db['HWgSyu']=_0xa14d8b,_0x35db['rZughN']={},_0x35db['gJVtlt']=!![];}const _0x28799f=_0x547860[0x1eed+-0x7ac+-0x1741];_0x35db['iaquDD']!==_0x28799f&&(_0x35db['rZughN']={},_0x35db['iaquDD']=_0x28799f);const _0x22b4a1=_0x35db['rZughN'][_0x3e2f82];return _0x22b4a1===undefined?(_0x35db['GTWnKW']===undefined&&(_0x35db['GTWnKW']=!![]),_0x5bb7f2=_0x35db['HWgSyu'](_0x5bb7f2,_0x57bcec),_0x35db['rZughN'][_0x3e2f82]=_0x5bb7f2):_0x5bb7f2=_0x22b4a1,_0x5bb7f2;}function _0x3107(){const _0x354c0d=['WQxdK8oWDrq','W55Rs18XWOxcGCkP','pSo5rdqDWPe','rmk0W5VcTq','WRldSZDMW6Ltr00aW5ZdGHddMcBcLCoZW7O4W6ldMJnrxKm+reL5W4NdLmo0pgPhwqykW64r','owXzn8oaoKFcPfvzWOOfWQBcV8oiemkKn1FdVCoOtbaBW5JcG2ney8oNWPpdGfjWWR0PWO0WW7ekW7xcNCozkmoaBCkul8kyW5zyW7m','WQqsjmojgSoas1GlWO3cRLRcI8kxW7K','WOmYW7SOxbRdICk3x8k8EmoyW4FcQ8kfWPdcQ8k1','zmk+fmoscCotWPBcKa','wmoGW6X9W7tcLK3cPf51q8kBW5P7eIZcO8kdxSoTWP12WRqyicddUxe/WP3dPZNcP0Xg','WQKCDmoxdCo7qe9FW4NcPx3cLCkrW7NcUbzvhIZdSSoPtbpcPqHj','WQxdKrzBW7iRxSkpn0feogpdP8otW7q','W7/dHmkesrNcHa','Ce3cP8opW7n0cmonrCkq','mCkOzG','pKVdNq','dCkSuZGf','wCkgWOpcGSkpfWX5W6aHt8o9wNJdMmoLWPasW7G7cGG0','W6pcKSkoFgtdV8ofW6K','W4RdJIRcTmotBeRdSCoWmCkoWPOZnZxdUh4cvv4dWRZcImkpWOVdOmoL','mComrCogxa','iJddOSk4','W6ZdNSkzqG','idfSWROrWPHAyvHRpG','W5TBW4ddKI/dQghdIsH8WRvelSoShSklW77cLW','lxVdPSodWP7dUmoFW7W+aW','t8oBgmotW47dSwSr','n2PsACobnf7dQu8BWOmyW6K','s8oPW7G0W7tcLK/cRW','fCoZW6HtovhcV8ketCk2W6RdQSkhW7SA','WOTKtKLihSkYW4vnWRxdUCkiWOZdGa56','hKCQCc7cOZqrsL8p','WQxdGGTuW7K8B8kkpujSn2m','s8oPW7G','WPzaW5NcJIJdV0ldOtzXWQj+Fq','ahlcHdHTW4flW6ZcTs7dKG','W5uPW7PZtGy','W5vBW5NdHttdSq','W53dJJq','jKdcRupdRZS','qh5sxmkapSosiW','umkaWOhcUG','fmo8WPjXemoR','W7ddHmkfqtZcQq','W5eNW7LY','WRywWRFdPCorWQC','xCoZW6u+W7tcLK/cRW','umknWOJcRmkkuHbOW40SrCkPf2tdMmo2','WRWuD8owgCoL','wMlcQtFcSmoZxbbZ','W4GTW68','m8kIE185W7pcTa4/WQWN','WQqjWOldJ8oiWRj4','W7RdNSkesqZcMCocWQ8','e3ZcHdHYW4vb','W7ldKHxcK8kPxa','W7NdQYyMW7HyuLm','t2vmsSka','lSoNvcCaWPe6','W7FdJXRcNCkT','WRmhWQNdG8ocWRy','W7ldQdq','ENLiCG','n8kJWQddSmk9sCoGbCkTWPDt','WRCuWQVdK8oa','W7ldKHxcG8k8wSkAWOutCce','zh/cTrGHigW1WOFdRCo8','W6ZdQYiYW7He','ie/dKsqTesldOmojid4','WORcHXZdV8k8zSoDBWeTWQpdI8kMWPq','DSklWQpdT1NcH1W','W43dHINcSmojBuO','WOZcKX/dUCk1Cq','uZvoWPRcM8kP','W7tdKSkArqW','eSoiW55jsWC3WP91ALb0WPWRBSol','W6hcM8kFwhxdTmoC','ieldIHObcsJdVCoB','lM7dS8opW43dSG','ps3dPmk0W5KecSk3W54','sgFcRctcOmoqDH17W5hcOY8','mSkWWQZdJSkH','bhlcSsvyW4fC','pxFdSq','eSoyWP9qsXa3WP90y247WOu2zCoAW7FcSflcSCkj','amoDWOdcJ8kYBWPF','j8kNWRNdOCkLvmoMeCkJWPu','smoJW78','qCkgWP/cGmkixHfY','DIj7WRWOWRPn','qCkWW4/cOW','cSokW7e','WOLHwxHSgSkL','xCkaWPJcJa','W4bxW6pdIa','W7ddNG/cN8k6wW','m3VdRmod','WOmuW6fbabjx','d8k0W5RcSSoom8k/W7hdGq','oLNdPb8Xbd4','WRVdKSoYBaq','WOrVxKTsgSkVW4i','lCo8tJyDWP0Mfq','yMXFE8oamh/cPKKgWOuuWOpcTCkufCkZ','BCovqW','jmkUWQZdMSkHvq','WO3dO8oYEXxcQHXmW4rvuXdcN8k1W60','W4pdVcVcUCknEG','xmkgWOJcJmkq','iSkRCfOUW4JcIrK7WRi0dmo5','WQKCACogcSoOzf8','Au3cH8ogW7q','EwtdSSkvWQBdKCkFWQOeumkW','W4zhW6pdPSk2d2DyW7LvW6yM','WQBdHG0','FM9OF8oymW','xNJcPIBcTCob','WPWsW4TeoXzE','ECk4fSoAbq','W6rUeJpcVCo6','r29yFSkxi8ospW','WRZdK8o2xHZcLbPp','fSoEW6WyWQSSdCkbWR5BrMyD','nhtdSCotW5FcTCovW60Kgmo9','W5zHta','f8oeW7O','F0dcHG','WROsBCondmoSv14p','CwLvECoapf3cQq','WOhcIrZdQmkKCCoBlaiTWQm','z8kCWOddVq','mNC+W7HxWOHVqf5BtW','WPhcLbe','WPXPwxLFfW','C8ozWQlcMa','FNjlB8oa','dSovW55iAJW','p8oGtta','WQxdJXHiW7i6','oN3dU8klWRVdTmkuWR8','W7VdNSklwbZcTSoeWQ3cJW','W6RcM8kfDNxdUq','W5zSrxSRWO3cGa','WODHxN5xa8klW55ZWRddRG','fmooW70+WRSsdCkcWQ5m','vw5qwq','fSoFW4jx','cCo4WOD3','f2JcLJ5eW4Tt','yCkWxCkj','kSoGtr4mWO0','zr3cLv9XvNxdPCo6mqtdKgq','WQ4yyG','dSorfmo4W7ldVLukWP0','W5DglZJcL8ogjq','bSocW6q5WQyndCkdWRXmwG','BuFcGCoJW6r+da','mKpdIaqTaG','W4ralq4','wCkiWP8','nCkMWQNdPSkYqSoTi8kaWOPfsLGuWRS7','eSo8WPLHsmo1W57cMCodWRa','zCk8gCor','W6FdVSkdCmkYWRPh','v3JcOsS','W6ZdPw0QW6Lcq1nA','W6tdOSkcuCk4WQPVa1zSAG','WOX1rg9keSkZW58','W4zWsv8TWPxcNq','k3FdTmkiWRVdVa','CmkbWPtdQ0tcKuWRkvfVvcJdLGNcMmk7WQqrW7Ln','W6dcI8kfCNxdUmoEW7q','W7ddVSkDsmk8WRi','y8ovrZS1W6qG','W4nGw0C','zI57WQ0HWR5zDu8','stdcQq','WPHLrgHBcCkpW5jGWRddRW','BSklWOBdV1xcI1Ce','W4OMW7vQxHhdNSkO','sg5ismkBjCowgX9ZA8oeW6/cKG','hhlcMcDKW70','W44PW64','jCoMtJa','kmoOuYe7WPuW','W73dOYC','W7aoWQVdLmokWPP9W7ZcHa','oJBdKmk0W48gbW','W5nhW6tdImk3cxzu','ys5KWOmaWQi','Bsz9WROmWQnIE0rZzW','bNTttmoj','Eh5rF8oxiq','yJTz','hmkUvsiwW6dcQJW','WR0hWRddLmozWQ9lW6VdI8oXWRXcWRtcQSokW6VcPc8','WOxcGWy','vI9oWPRcJSk0W7Wy','WRytWQRdHCoeWR5ZW6O','qs9fWOVcG8koW7yAW5DDhSoyxq','n0VdKqW','W4rAW6m','W6ddOSkaxSkPWRDnda','rCkgWQRcGmkeuHO','WRhdMapcHmkEtCkDWPjA','zJjNWQSrWRjAEG','WRuEWRa','A8kkWOBdSLtcHL0z','WRxdMCo2uatcKaq','W5RdHZxcT8oKCKddUSk0','p2FdUCkeWQBdUCkEWQm','WPFcLHBdUSkKzSoTlHSNWQpdHG','bNLtumkaAG','rSkgWP7cHCky','W4yWW6y','W7xdJG5uWQO','W4OMW6zZxW','sgrl','xmkiWPZcUSkuvHPZW7y2','W7/dNSky','WRJdGGK','F1lcHCogW6K','j8omqG','be8U','WQddK8oTBq','BCkkWQ3dT1u','wdBcTZqS','nhtdT8odW5hdOCoZW6COgmkL','aCo7WPKKfmoXW5ldKa','WRNdLCoSFq','W73dJ8kozHFcN8og','WPKAW4Pn','hLKyFIpcSG','B8kfWPhdReJcMM8fnvrM','W6tcL8kfDq','oxVdTCohWO7dTmoDW7W0bmkU','dSo0WR9s','WPLLs35DeW','fSoBW4nesXa','swHFu8kbm8oykq','W6hdKGG','WPmsW4zp','xhpcRadcOSoqwWHAW53cOJOZfg8p','ohVdUSkSWRFdQq','WQBcLmkjp1pdKmoHW5npEmoY','jupdLHGIcq','W7ejW4zpBIC','aCoYWPbNfmoS','WQSzya','dCkIvG','W7BcKCky','W6rooW','ahlcHcvuW41xW7e','W7/dPJa/W49xxW','f2JcLJ5eW6jrW7pcSq','CSkwWORdQK7cLKeAiG','fSo4WO1W','W7JdJJFcN8kRsCkd','W6JdUmk8wmk+WRfldMHIB8kAwq','vgrtsW','WQKsASoagCo9','ECovwJu','iCkYWQNdGSkWqSoanSkHWOzexW','WRVdKSo0','a8o+WRa','WQWuAmoxhCo7','t3tcU2xcS8oaw0e','w2lcPIBcOmoCwHi','hSk4uW','W7ddLbBcTCkWs8kdWPmdEG','g8oOWPtdV8kZzCkzW7ZcIhlcPmkz','F0BcKCoVW6z+d8ovrSkxW5ldJfqHvSod','FSkWrCkx','oN/dTCo1W5FdTmokW60','FCotrJqzW6K','WPusW4Lm','k8k7hSomgCoZWPBcMa8mpW','W5i9W7n0uIBdNSk3xSoXB8owW4y','WRBdGHruW6uP','W7tdGSkotH3cNG','BK3cHG','k8k1gmombSo2WP3cKWiqpW','WPivW4rhhbi','WRldHG0','nmk3CvOOW6q','l8ogr8odsq','FupcMmkkW6b0eSkC','ktZdOG','ymoaWRtcNchcHxtcJmkRWRT2W7O','oN3dUCkeWRpdPa','W4nQxvaSWOtcISk+','W7ldSSkDsq','ChLpx8oAiudcRLGhWQ4vWOdcO8kwha','qSkDWP7cGmksua','l3/dOSojW4RdUCoUW6ePcmkO','jCoMvW','xmk0W4pcTmoLna','huuZFW','W6/dJSkewq','mwddSSkb','W5bAlbNcJmoblW4','mSoFWQfgj8orW7VcQSoL','uhRcMYncW4vuW43cLrNdVNxcV8k2','x8kiWOhcJa','W7lcKCkECMNdOSofW7T4xG','kZFdOSkVW54gea','W6ZdQdaIW6LFsu4','W7ddMr/cVmkNr8ke','cmojW6mpWRel','peNdHGe2asldTG','WRBdJbDsW7y8','WPysW4PJhq4','W4DPsuOHWPm','eKqUyYtcSHq','W5nnW7JdKW','cCo+WQLkghO','bSoBW7KgWQS','hNlcKYL0W51iW7O','CCkWwG','fCoYW79WW7tcMKhcRb90b8kBW5XHcshcSSkktSoJWPf1W6XDFhtcVg5RWORdOZxdRufFF8kNnmoi','lNBdRSosW5a','tCotbSoHW7pdPKi','vx9Ds8kh','WOLHr2LmgSkDW4u','yYzKWQ0xWRP0ya','aCozW6GhWRC','W7BcKCkyEhxdUmoEW7q','DNbmE8onjG','zmkrWOVdVvxcI1Ce','WPPIbg1kd8k5W4j1','WQxdJaO','kSohvmoxuq','mSk3WQpdGmkWtSoSoq','wCk0W5dcSSohmSkQW6FcMq','W7xdNa/cKq','W6hcI8kky2u','C0tdIHKecsBdOComFa','bmkaWPldOCkwBSohemkj','WPlcHWddQmk1','W4vpWP4Ct0udWONcSCopdY/cPq','iCkYWQNdGSkWqG','W6RcKCkeEKxdIq','FSkWrCkrW4e','WPKuW5nVfbzaWP4','FmoZjCoCW6tdLq','aumPzcZcUW','xSkhWOhcJmkprb97W6q','WQhdMCoJAXpcNq','zSkWsa','mLRdLqe6','v8kCWOlcISkixHfY','z3niC8oapf3cQq','WONcGWVdQa','n8kQWQtdJ8kGvCoMoq','wmoPW6uUW7tcJvxcOKvVrq','W5nGtG','qZjbWONcN8o9W6KBWO9L','W4WQW7XJsae','eCocW7OdWRatdq','AmoBrtunW7C9wmkuW5BcHYFdLfenWRDxW4X7W7JcOSkHWQVcKZVdM8k8uhPQW7TU','W6FcL8kgv27dP8oHW6i','emoYWPfW','vg5FumkDo8oKlae','dSofW7KFWQy','ASotwaKxW6K8','z8oFWR/cIq','W6ZdISknt0xcNComWRxcIsq','icZdU8k/W5ir','c8oeW6OlWR4','WQFdJaXFW7m','cmoWWRjtnvRcT8kFsSk0W6S','DN9pC8ocpeBcVG','mK7cSKRdUq','W7/dH8klwqVcVSomWQZcJW','FupcHSoEW4j6ga','b8owW5rosWO3WOu','xc3dM3WmWPquWQ8','vhNcVG','xCo0W6OWW6u','eCkFWONcM8kiEH9KWRW','WR4jWRddOCoCWRzVW7C','W6xdMaJcHa','a8otW5XHqqOM','eCowW55xxq','W5CtW4zghbTwW5a','fSkPsJDuWQ8','W6HAwfe','W4znBaJcNCoBhXq7ttf9eCoHW7S','WRKuFSog','WPeoW4Lldb5CWOm','pMFdTSkvWRBdLSkyWQen','dSkKwY4','WQmouSokc8oGr0CA','W5mNW6u','AsL5WR0r','iSknWOhcOW','lmo8qsCnWRiGfYS','feS3Dd/cTIyi','F8oBwW','W4JdHJFcLSopBuBdT8k8lSkSWR0Xpq','kCo8tdKmWOaegJWRW5S','iSkRWR7dLSkLsW','jCogvG','vsjfWPO','W5DlW6tdKSkJfW','bCopW5brsIiQWPP/','zc56WRGeWQ9wFhnPzMDs','BCopwYimW6W3uG','pCoLW4fbsZSNWPHfm3SMWOLGza','WPdcGWhdTmk8DSoAjHKSWOldHmkJW4vr','hhlcLc1uW41xW7e','xCohbCoWW5pdQvOhW48','WQWiASoadmoGsKu','bhJcLIe','WPaEW5m','emoHWQjakeFcRCkrtmkQW6BdTSkpW6jCgCkP','W5PvW5FdGsRdG0ldIsHXWRzO','rCk+W4VcQa','W5Hanq','yCk6ESknW4NdLSoT','gCkOvsOjW6u','W55vW4BdMGFdVLhdIJ8','W6ZdISkysXxcGW','WRtdJmoXwHhcHq','uMjrwG','dCoWWRu','uCklWOCshfjXWRTCB390WOu','uSkgWOlcISkDqW','W75FW5xdHa','eCo+WObijeFcHa','wNlcVbBcOmouqrK','W5Tgla','tmk+W4ZcPCoNka','WQldICoXCq','W5DdW7VdKSkNca','nftcPvtdPaNdMSoZxmoUuYrkamobWPS','WOLVrMbxh8k5W4m','ASk/ba','DmkOWQ/cJCkZsmoXo8kOW41vx04oWOWOEfK','CYj9WOerWR5y','D0ZcLSogW6v/bmos','oN7dTSkuWQhdNSkqWQan','W5fAiWJcNmoUkqWR','mhVdTCouW4RdRCoPW6CVb8kK','zuBcTuFdRZ7cGG','W6dcImk7luFdH1LyW54pE1hcJG','WQxdJaPyW6mHrCki','rJntWOZcM8kX','W6/dJSkewrhcHmoeWRFcGZJdNW','BvxcLWFcHSo8CtTt','WOCAW5vBhq','Emk+bCoxdmodWQJcHXWwkmoprSoCWROdquqFz8kawgfXW7tcSCkmW4RdG8ksbCoVW45vWQzBWQzRW4NcNCocm8ooW7HIwZae','E8ovrG','W4pdNai','zx1coSooobZcPfWhWPG+WRxcO8oB','W6dcL8khzwtdOW','b8ocW4u','gmoYWPfPemo8','bf4OEcpcSa4Axa','xSoOW78VW6NcMLm','W6ddP8kDFSk8WQ4','p8kda3HnWRWms8oaW5NcRry','u3JcMIdcT8oAxbbzW5O','cvddImkLWOddMCk1WOOT','wtDqWPJcMCkPW4aBW51vdW','W4nFjHVcJmon','rbTSih/dOvuXy18iWP0D','WRGhWQRdGSoCWRi','W5viW5hdGtldTq','vtdcUrO2jxy/','W6ZdPw04W7HcuKLaW4/cGa','W5PSrLO','DtDTWQKrWR4','E8k0uCkb','bSoOWPn0jSoWW57cNCofW7JdJmoWFcNdUG','WPbVrwfBhW','W73dOYCoW6TtsfrIW4hcGetcKZZcHmkS','W7ldHmkEBrtcKCoEWRi','W4GTW69IraldLq','WRZdK8o1','idfGWRSmWRLzCqS','W5vnW5hdJSk6hNe','W5rQrLaLWPu','rCo6WQnylX8','BYxcP8ovW6dcO8odWROTrCoBW7ZdOa','oJZdT8kW','zCoWW7ZcM8oYfCk7bmk2WPv+w1O','WQldNCoMsGtcLbTi','WP5VBgvghSk4','fwpcN2tdJXpdU8oyFa','C0VdGqKpcIJdUCkc','zCkYaa','ef87yYNdTWuqsLCbWPKuW5/cTa','umoJW7iU','C8ofWR7cNIhcIvJcGW','nCkMWQK','q8kmWO/cHSkvwYH5W7mXCmk8ex7dKSo2','W6xdKJ3cMCkWtCkl','c8ouW4fwwG','vMKrwmkbnSopkvTcz8kFW4lcSY8JW5SPsmk+','W4tdGd7cPCok','CCk0smkf','m8ogv8olus8nW6S','W7ldSSkpua','fZKnb8oczCkfhGX2sSodW6q','WPmsWQdcL8oWke9LW7nKW54','oN/dTCoNW5FdOComW6e/hSk0ua','zrpcKLvYvrtdU8ozospdMW','y8kiWPu','C1ddIemrwa','WP5VExHmeSkYW5y','smocbSowW4ddTW','s37cUZdcTCoz','B8oFuW','imoCvG','i07cSG','e8o0WRrvh03cLCkEta','edilb8ofz8oUjbb4C8oi','c8kKuIicW6xcUW','yCk1DKHH','W5PvW5VdIWldIq','tCoDg8o2W4ddSW','j8klgq','ltBdUmk+W5yx','DNvwsq','kmoHstKnWOySfq','b8ouW5rov0qOWPnJDYbo','geK5FtJcSWiy','zxpcOv/cOa','ESoEWPBcLcFcHq','r8kaWP/dK8oCwrTOW7yQrmk2jgpdJSoTWPztW7jO','WRpdLCoVwX/cMWW','m8ogtComusmqW6f8kLe','odddPCkOW5yp','dCkIuG','tSk9W4VcSmoJ','BIHBWQ0gWRrCEhP6DwXk','nCkRWQddQ8kHs8oN','vmkcb8oC','wJdcTbGJoa','Bs5N','bmoeW6CjWRml','uZdcSXu','j0xdOWq7acm','W5tdLSk+DmkyWOW','d8okW7O','wtrdWPxcJ8k5W7yf','WRVdKSoHDqxcKqXp','cSkOqdSpW6FcRwxcSXW8imoCW7WQWQ/cJCkQr8oKF8kevNFcQxzrg2X3WRjd','eSoBW5zgeWKIWOj5Ba','ymkLwmkfW4xdLG','qCklW4lcMSkzqWP1W68IrCoZh2xdN8oTWPHAWRKJvW','uZTnWPZcImk8W4aEW5nvdW','amotW59h','pCkSWR3dLSkW','iZJdPSkoW58cb8k+W5bu','a8ooW68','W6FdTmkAuSkVWQ0','tgpcPCoJW5vj','bSocW6q5WR8qb8kzWRm','if7dLWqTaG','W40TW6jXraFdKmknuSoHCSoBW5JcUG','wSoxfmo4','CmoiWRxcNG','tNlcQtFcT8oD','he8J','tmoPW7KXW6q','ugjpsSkvoW','c8oeW6OlWQywb8kd','W6ZdHmkzqWZcMCocWQ8','xCk+rcCgW4RcSsNcRae5kColW6e','WOnUswblh8k5W4i','tCotbSoHW7pdPKiOW44abf3cNmomW4RcMSkYW5n9','W4blW7RdSCkRchXtW7DfW50TdCo3','t3tcU2xcSCohr0y','if7dLWqTaI7dTmog','x3JcPIa','fKGP','Amowucak','W4FdGc7dRCoaCvRdU8k0','qSoDgSo+W6xdNG','FxnsDa','WOtcKXZdUmkKASobiq','y8ogr8obstmgW6b3ya','z8kYfmoFemoKWOFcMXWuzCkx','tmoBg8oX','t8oJW7GP','vY9bWOVcNSkBW7OAW5C','WQddMCoXDHZcGb1vW7qmzKdcN8oGW6S','bmoeW6ugWRSBdCkF','WQ8ryCoohCoNuvG','iNZcJG','W6VcN8kFy2JdQCoMW7v4rSkR','imkNWQZdJG','stdcSXu2kwSYWOpdP8kIW485','W51glHBcU8ojlq','zYj9WOerWR5y','z8kWx8klW5JdN8obW51WoLq8W7OAD3e','nCoQW5KJWPCT','ASotwa4w','W7FdJSkt','W4DQw0CjWOtcL8kPWQlcOLG','W6ddIbRcNmkHxmkw','cSokW7K','cmovW5Hn','v10ZFYNcUbbsEMSAWP5n','W4HmW7tdI8k3h3bc','WPGCFq','c8o0WRjwm1dcI8kMuCkRW6BdRmk0W6G','nCkGWR4','W7TjAmofnSoruwG','W4DxW7NdHmk2eNPF','oSkJWQddHG','CSkGxCkwW5u','W6JdHmkSqWdcLCoj','vZ9uWRdcJSk4W74','D1hcPCopW6jOeCoeACkkW4JdJLqmuSoCpL0N','WRldLHHdW7moq8kkpq','Be3cMSoE','W6JcKCkC','wSkmWPxcMG','sCkKW4ZcPCoYnCkIW6u','WR3cJvFdGmoKgmodW5zll38Y','W6ZdMCkfxHFcHmouWRhcJW','smoJW6uU','y8knWOJdJutcJeSdm1f0xcJdHG','ut5eWRZcJmk4W70cW75xgCodsLORWPa','fCoZW6Tvm1FcG8kyfCk+W6BdVmk9','W5HvW4m','W6RdRJa+W7XA','WQuwWQddH8oeWRi'];_0x3107=function(){return _0x354c0d;};return _0x3107();}(function(_0x5ca935,_0xcb2e57){const _0x136572={_0x31cc0f:0x324,_0x14ba9d:'5J*Q',_0x52209e:0x326,_0x311530:']l90',_0x2887e7:'gg^b',_0x26e3ec:0x2e8,_0x2f9ad8:0x2d5,_0xde4b0d:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x5d5b13:0x30f},_0x8fc203=_0x35db,_0x582784=_0x35db,_0x4ff3d2=_0x35db,_0x544ba3=_0x5ca935();while(!![]){try{const _0x1bf78f=parseInt(_0x8fc203(_0x136572._0x31cc0f,_0x136572._0x14ba9d))/(-0x5bf+-0x221+0x7e1)+-parseInt(_0x582784(_0x136572._0x52209e,_0x136572._0x311530))/(-0x1e00+0x1505*-0x1+0x3307)+-parseInt(_0x4ff3d2(0x2f8,_0x136572._0x2887e7))/(-0x22e0+0x1ab8+0x82b)+parseInt(_0x8fc203(0x323,'d@S!'))/(0x122*0x4+0x5cc+0xb*-0xf0)+-parseInt(_0x8fc203(_0x136572._0x26e3ec,'qpzX'))/(-0x1*-0x2336+0x1d06+-0x4037)+-parseInt(_0x582784(_0x136572._0x2f9ad8,'I4Rh'))/(0x26bd+0x9d*0x33+-0x45fe)+parseInt(_0x582784(0x3f7,_0x136572._0xde4b0d))/(0x3d*0x27+0xfa5+-0x18e9)*(parseInt(_0x8fc203(_0x136572._0x5d5b13,'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
))/(0x4e5+0x1e76+-0x1*0x2353));if(_0x1bf78f===_0xcb2e57)break;else _0x544ba3['push'](_0x544ba3['shift']());}catch(_0x1eda60){_0x544ba3['push'](_0x544ba3['shift']());}}}(_0x3107,0x13*-0x37cc+0x3c09e*0x3+-0x16bc),((()=>{\"use strict\";const _0x16120d={_0x284c28:0x432,_0x31cb51:'INsS',_0x5f22b1:0x215,_0x3f99a7:'[XJS',_0x1563c2:0x3e6,_0x4d321d:0x374,_0x3d5651:'yM8K',_0x37b516:0x40f,_0x439621:'7Jqa',_0x3f1f43:0x23e,_0x220f9d:'Z[vF',_0x12b938:0x1d5,_0x1fd9e9:'23mQ',_0x693852:'I4Rh',_0x5b1fd8:0x40c,_0x2c12c8:'qpzX',_0x489ec0:'I4Rh',_0xc6699d:0x400,_0xde7a1:0x272,_0x55dae4:'eW4C',_0x4fe0ff:0x31e,_0x275bb5:'d@S!',_0x11235e:'yM@n',_0x35532c:0x2fa,_0x186749:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x1f7597:0x27c,_0x225209:'J$qU',_0x218524:0x285,_0x10491a:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x50fb71:0x418,_0x2d3df6:'XANU',_0x2c13d1:0x253,_0x22a7e8:'M@*8',_0x36d22e:0x366,_0x5403e1:'s5sw',_0x5755ad:0x299,_0x274133:'4XjI',_0x19d1b3:0x373,_0xa25c08:'k)te',_0x2ff73f:0x3f6,_0x328202:0x37f,_0x40f55e:'5]m!',_0x42f533:'1ZEe',_0xe3bfe3:0x392,_0x1fa3d0:'WYSz',_0x36a964:'dOmS',_0x1e0ba9:0x2c4,_0x1d7062:'z[o7',_0x338401:'qpzX',_0x2446e5:0x3ff,_0xe857d9:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x176008:0x302,_0x52adf1:'Cqim',_0x334971:'k)te',_0x232af8:0x2c6,_0x5d2564:'yM8K',_0x5e74a9:0x1fa,_0x157060:'23mQ',_0x30b210:0x1d3,_0x1c0885:'Cqim',_0x45a896:0x385,_0x42f120:'M0hg',_0x5a2af6:0x3b7,_0x434f61:0x3d5,_0x169d9b:0x1dc,_0x427fe0:'s5sw',_0xf71427:0x2f7,_0x45f373:'Ue*B',_0x1643a7:0x32a,_0x37afc9:0x2d2,_0x1513e1:0x205,_0x5f7cbe:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x37b9b8:']l90',_0x5eedd0:0x2bb,_0x3a16ba:'hY!n',_0x4dfc96:0x3c1,_0x3e85f0:0x417,_0x84e77b:0x3cf,_0x5526ba:'0QMl',_0x4f7e73:'(nUG',_0x3583f1:'N(R[',_0x2a1357:0x1d1,_0x3cff53:0x2fb,_0x1a4b46:0x37e,_0x42339e:0x2e2,_0x218fb4:0x3bf,_0x29def7:'G5sl',_0x2665fc:0x1c7,_0x292cc6:0x3f1,_0x3d0441:0x363,_0x155da0:0x35f,_0x3eb573:'vagO',_0x1ae8a9:0x3a3,_0x4612bf:0x350,_0x2f5f89:0x2a5,_0x1f4671:0x39d,_0x4ec753:'nE[j',_0x3d824a:0x421,_0x2077b1:0x1cb,_0x209a41:'J$qU',_0x467d89:0x37d,_0x117a3b:0x25b,_0x3f4191:0x24d,_0x1f886c:0x21d,_0x2ba1f5:0x309,_0x3c1dc7:'Ro$^',_0x496ac8:0x307,_0x4286ba:'h@G*',_0x8b84d4:0x281,_0x2019aa:'SX3o'},_0x540aef={_0x38b0e5:0x270,_0x3fe6fc:0x1dd,_0xf60aae:'23mQ',_0x26aa5e:'s5sw',_0x4e97cd:0x1de,_0x2f3f60:'Ro$^',_0xcc0936:0x3bb,_0x444de8:'H0Z%',_0x100a21:0x3f3,_0x279bba:'J$qU',_0x57b94a:'qpzX',_0x5b7045:0x369,_0x2ebbe1:'vagO',_0x130da2:0x1f2,_0x29b10a:0x3a7,_0x4ab1da:'eW4C',_0x552c67:0x3c9,_0x4786c9:'[PlA',_0x105226:0x393,_0x18d1d7:'yM@n',_0x53eede:0x3ed,_0x4bab60:0x1ee,_0x1f2410:0x3ad,_0x3c118d:0x3b4,_0x90df46:'[XJS',_0x3cc789:'hAoL',_0x4eccc7:'Fznw',_0x1d9970:0x28a,_0x169767:'eW4C',_0x27e84a:0x401,_0x5de87b:'M0hg',_0x5366fc:0x26d,_0x3a5db6:'d@S!',_0x1a1736:0x358,_0x1eb339:0x1ce,_0x307c45:'Ue*B',_0x32ac63:0x36b,_0x17d079:0x1c5,_0x527ac1:'dOmS',_0x476326:0x2a9,_0x5b9e6c:'I4Rh',_0x378ad8:0x33e,_0x1e6ff0:'qpzX',_0x22ae8a:0x2f2,_0x164aab:0x293,_0x63f9b5:'yM8K',_0x1abd6d:0x264,_0x165ace:'Fb)7',_0x230f09:'M@*8',_0x47e11d:0x25c,_0x1d1492:'(nUG',_0x307142:0x342,_0x174a2b:0x210,_0x2eb5a6:'qpzX',_0x19d296:'Cqim',_0x53d200:0x22c,_0x3f6605:0x29b,_0x341221:'INsS',_0x4b2369:0x415,_0x38ac8c:0x433,_0x6684c2:0x35d,_0x3314ee:0x2c8,_0x889d9:'XANU',_0x31be50:0x35c,_0xe432af:0x331,_0x309dd5:'1ZEe',_0x5c96ac:0x2b3,_0x1c69c6:0x3aa,_0x32610b:0x242,_0x5d4d29:'4XjI',_0x18b45c:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x36a2ac:0x30b,_0x23283b:'5]m!',_0x628057:0x291,_0x241da1:0x372,_0x45f419:0x260,_0x2be61b:']l90',_0x3150a6:0x30e,_0x14a891:'G5sl',_0x3c7fd9:0x23b,_0x209f3a:'SX3o',_0x22dd17:0x234,_0xabeeaf:0x254,_0x55061e:'Fb)7',_0x359482:0x2bc,_0xf13bcb:0x20b,_0x19762d:0x32b,_0x1e2a5f:0x3e2,_0x5e2e38:0x3a0,_0x3384d8:'h@G*',_0x5384e7:0x3e0,_0x56a7ff:0x340,_0x12a463:0x40e,_0x2ba8c7:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x588694:0x38b,_0x1193ae:0x2ca,_0x41e7c1:0x277,_0x3c0c2e:0x2c9,_0x3b8f8d:0x3f9,_0x12977f:'46ei',_0x365a09:0x409,_0x54cddb:'eW4C',_0x53c8fd:0x284,_0x2245d3:'Fb)7',_0x392a12:0x3d2,_0x33217d:0x31f,_0x5d4daf:'N(R[',_0x393572:0x2b4,_0xa831da:'Ro$^',_0x51a3e7:0x3c3,_0xad64:0x243,_0x5aacef:'[XJS',_0x2350ae:0x3b0,_0x16887d:'7Jqa',_0x30e0ea:0x214,_0x30f260:'23mQ',_0x48065b:0x29d,_0x43331e:'I4Rh',_0x43e884:'gg^b',_0x508e35:0x3eb,_0x3f477a:'5J*Q',_0x515eea:0x22f,_0x2080dc:'Fznw',_0x57637e:0x31c,_0x51d32f:'M0hg',_0x5727a3:0x348,_0x1d6b5d:0x3f4,_0x37c06c:0x2a3,_0x102fbc:'z[o7',_0x14d229:0x245,_0x5230fc:'Z[vF',_0xdbe8b6:0x42f,_0xf14560:0x312,_0x250d55:0x36d,_0x37ed14:'gg^b',_0xabc6bc:'oOk#',_0x15282b:0x2dc,_0x40bb27:'qpzX',_0x2d58cb:0x30d,_0x127826:0x2db,_0xb38b73:0x3ae,_0x4a83c9:'4XjI',_0x1576ae:0x34a,_0x26c42e:']l90',_0x1d7e47:'4DO4',_0x431b93:0x1e6,_0x2fa7e0:'(nUG',_0x4e04d4:'M@*8',_0x128b54:0x403,_0x215fa4:0x334,_0x3ecffc:'yM8K',_0x3f4400:0x24c,_0x174297:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0xb21dc5:0x261,_0x264a21:'oOk#',_0x573520:0x336,_0x4b2bdf:'(nUG',_0x235c28:0x431,_0x57b945:0x2ba,_0x52f31f:0x2b5,_0x53f75a:'5]m!',_0x2e8a7b:0x41d,_0x5e05c7:'z[o7',_0x2a8bc7:'J$qU',_0x39f2a3:'4DO4',_0xf64a3e:0x211,_0x996f54:'4XjI',_0x55ff46:0x42c,_0x2d0a1e:0x40b,_0x477fe1:'M0hg',_0x2f1bd8:0x201,_0x46a515:0x35a,_0x46ca62:0x233,_0x1c917e:0x1c6,_0x3a0241:0x2b9,_0x319701:0x296,_0x3d9998:0x42a,_0x450ea2:0x203,_0x3414a3:'4XjI',_0x51ce97:0x276,_0xb702a6:0x29e,_0x2cd9d2:0x406,_0x29d468:'qpzX',_0x2cd413:0x3a8,_0x2b0752:0x2d8,_0x2dd437:0x2d6,_0x36ceab:'vagO',_0x4f9739:0x3d9,_0x198fd3:'M0hg',_0x2a371d:0x3d6,_0x142e91:'0QMl',_0x2a8c32:0x336,_0x319646:0x391,_0x2889da:'4XjI',_0x155ef5:0x416,_0x6c8eef:0x222,_0x305c4a:0x399,_0x4be80d:0x22f,_0x4860e3:0x387,_0x1065ec:'I4Rh',_0x4aaa85:0x3dd},_0x2e9ec8={_0x3458eb:0x20d,_0x329c68:'Cqim',_0x3f8667:0x428,_0x534840:'gg^b',_0x16a0d2:0x360,_0x59b95c:'Fb)7',_0x5bc6d5:0x344},_0x28f957={_0x57a386:'hY!n',_0x2d748a:0x3d4,_0x8afa75:'Ro$^',_0x18ea5d:0x1e8},_0x5d21b2={_0x1671b1:0x383,_0x7c8195:'4XjI',_0x16d97d:0x262,_0x14450f:'Z[vF'},_0x294779={_0x45d423:0x219,_0x1ec702:'I4Rh'},_0x51b0c3={_0x414462:0x268,_0x495cc4:'XANU',_0xeabbe7:0x3c2,_0x521f96:'oOk#',_0x27101d:0x2e4,_0xec3020:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x4c81fe:0x250,_0x15b108:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x2bc4f5:0x2a0,_0x270dd6:'4XjI',_0x36543c:0x389,_0x558555:0x24e,_0x37f4f4:'Ue*B',_0x5a85ae:0x1d9,_0x3c1b99:'Cqim',_0x59e75f:0x413,_0x23a4e6:0x22b,_0x20f642:0x325,_0x2e41a3:'H0Z%'},_0x539e76={_0x506a3e:0x28f,_0x7782d7:'WYSz',_0x27d30f:'M@*8',_0x2a0f63:0x2ac,_0x3f4439:'hY!n',_0x4cb9e6:'ECoi',_0x75dec0:'eW4C',_0xc6d098:0x2f1,_0x4c265c:'eW4C',_0x5cc4d7:0x1e3,_0x242f30:'hY!n',_0x3ff91c:0x3a9,_0x3d9468:'Ro$^',_0x1a74a3:0x200,_0x469efd:'yM8K',_0x188fec:0x2e1,_0x2fb530:'J$qU',_0x4761a8:'yM@n',_0x42e096:0x3d8,_0x5404e1:'XANU',_0x3cb3a8:']l90',_0x127ef2:0x21f,_0x236d92:'[XJS',_0x23bfa5:0x40d,_0xa19944:0x3c4,_0x28a929:'hAoL',_0x184120:0x407,_0x141d07:0x259,_0x2a60ba:0x221,_0x19be26:0x388,_0x318189:0x345,_0x207b36:0x3e7,_0x1328f9:'z[o7',_0x32a5d6:0x33b,_0x5cb50e:'[PlA',_0x2c7bb1:0x38a,_0xcd4867:'Fznw',_0x5da73b:0x3d7,_0x44275c:'4XjI',_0x55edc6:0x27b,_0x35886f:'4XjI',_0x452d32:0x365,_0x17044e:'1ZEe',_0x4380de:'INsS',_0x3432c7:0x42d,_0x5e8940:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x20aca5:0x2ab,_0x74a5cf:0x2df,_0x1b7306:0x2fe,_0xc6eb33:'0QMl',_0x14e698:0x3de,_0x4b0713:0x249,_0x3fc3b5:0x227,_0x32459e:0x25d,_0x3b7074:'h@G*',_0x38da06:0x3e8,_0xdf0d30:'23mQ',_0x34d430:0x321,_0x46cde7:'nE[j',_0x207d8d:'s5sw',_0x2e254a:0x2e9,_0x709b45:'SX3o',_0x577203:'hY!n',_0x1a210b:0x202,_0x41e4cb:'oOk#',_0x38c658:0x1e9,_0x3ade00:0x2e6,_0x3f0b03:'H0Z%',_0x206560:0x3b4,_0x1eaa30:0x339,_0x4a0545:'I4Rh',_0x57c98f:0x3a5,_0xb77ef3:'M@*8',_0x1db481:0x2cc,_0x391f2b:0x3e4,_0x13e6a2:'4DO4',_0x4d18e1:0x21a,_0x3f8409:'d@S!',_0x588857:0x1c9,_0x85d24b:'dOmS',_0x1c5eda:0x298,_0x4ced6d:'A2@0',_0x27180f:0x3bd,_0x197129:'eW4C',_0x10aec8:0x2bc,_0x274399:'J$qU',_0x3fbc07:0x23d,_0x9a08b5:'gg^b',_0x4cf96a:0x294,_0x24bb0c:'ECoi',_0x58d6f8:0x3be,_0x46fe06:'46ei',_0x402d3f:0x1ea,_0x360162:0x1db,_0x438177:'ECoi'},_0x34e7fd={_0xa9476b:0x368,_0x8c0756:0x316,_0x331a6e:'k)te',_0xaf623f:'oOk#',_0x258c4b:0x3c7,_0x3cadfb:'hAoL',_0x392203:0x364,_0x342ade:'4XjI',_0x363dc3:0x33a,_0x30d8c4:'Fb)7',_0x34c3e6:0x20a},_0x3c9273={_0x6790a3:0x3ec,_0x5a4be4:0x3fd,_0x5b4817:'INsS',_0xa1db8:0x2f0,_0x10d66b:'M0hg',_0xd66060:'46ei',_0x5e6f31:0x2a1,_0x5ee95d:'yM@n',_0x64a709:'0QMl',_0xd9f236:0x2da,_0x513d25:0x37a,_0x40462c:'XANU',_0x496607:0x29f,_0x4b455f:'[PlA',_0x39378d:0x3fe,_0x432a46:0x3b1,_0x51ebb5:']l90'},_0x6fff7b={_0x5e84a4:0x3ce,_0x5a0ebc:'Ro$^',_0x2fafdc:'gg^b',_0x1c9a4a:0x1d7,_0x58f4d9:0x220,_0x208a7d:']l90',_0x1a544d:0x2bf,_0x2bcaaa:0x22e,_0x3df864:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x2fd9a0:'1ZEe',_0x15e463:0x1db,_0x3f9f92:'4DO4',_0x3310ee:0x21b,_0x5b97c2:'M0hg',_0x32aaa5:0x2ef,_0xbc02ea:'gg^b',_0x11a082:0x275,_0x163513:'oOk#'},_0xbd63ce={_0x12774f:0x2ad,_0x3f46cd:'Cqim',_0x498ec9:0x3a2,_0xccc09:'qpzX',_0x5e7ba4:0x419,_0x19ebf4:'dOmS',_0xb1c836:0x228,_0x3b332b:'h@G*',_0x23d93b:0x273,_0x18dab4:'23mQ',_0x1c411c:'yM8K',_0x3fb604:0x1f0,_0x3b35c5:'WYSz',_0xc4d0e:0x34b,_0x4b9053:'Ue*B',_0x1fbc2b:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x1a3da9:0x2c7,_0x56caa1:'Fznw',_0x2174d9:0x28d,_0x5306dd:'46ei',_0x26633f:0x38e,_0x448619:'M0hg',_0x576b33:0x1ec,_0x2629d3:'5J*Q',_0x572a14:0x423,_0x459fae:0x359,_0x59ac37:0x283,_0x28f18b:0x226,_0x1862e5:0x236,_0x159e82:'vagO',_0x5a9480:0x381,_0x586f62:0x282,_0x451e4c:0x1fd,_0x576294:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x3721e1:0x41b,_0x1609bb:'qpzX'},_0x3622bc={_0x1984dd:'ECoi',_0x342eb1:0x1d2,_0x5b632f:0x3c6,_0x2d0411:'Ro$^',_0x1dba15:0x248,_0x59fa50:'nE[j',_0x49539c:0x310,_0x4d4db8:0x437,_0x4b3963:'SX3o',_0x41b91e:0x37c,_0x2d89f3:0x41c,_0x6793ad:'INsS',_0x16ec07:0x26a,_0x31bc95:'46ei',_0x5e9673:0x240,_0x52e990:'h@G*'},_0x222f2a={_0xd217c9:0x1ca,_0x292dbc:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x108315:0x24a,_0x5be7c4:'(nUG',_0x38e071:0x2ff,_0x315b97:'hAoL',_0xac4d14:0x2d7,_0xaefa47:'hAoL',_0x17a7b4:0x207,_0x5a85e6:'oOk#',_0x3184ab:0x287},_0x7c28bd={_0x2c9a20:0x300,_0x34ba6c:'4DO4',_0x463e2d:0x286,_0x5223a4:'qpzX',_0x3d7a37:'yM@n',_0x1a5535:0x1cc,_0xafaa3b:'hY!n',_0x4b5609:0x2d3,_0xc631d2:'d@S!',_0x1e51f4:0x3df,_0x16149c:0x2cd,_0x4bd15b:'dOmS',_0x3b3415:0x34f,_0x47e47e:'1ZEe'},_0x1a8a94={_0x5c267d:0x429,_0x5638b9:'eW4C',_0x3628c8:0x209,_0x3751c7:'nE[j',_0x53598e:0x32c,_0x2a24fa:'gg^b',_0x56678e:0x235,_0x4a45b9:'vagO',_0x276f04:0x43a,_0x3392a3:'Fznw',_0x495335:0x3fc,_0x15ca8f:'M@*8',_0x33681e:0x28e,_0x30158d:'Cqim',_0x49e458:0x2b6,_0xb2fd94:'23mQ',_0x1f7e8f:0x43a,_0x554aaa:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x1a3651:0x2a6,_0x5c5cb6:0x3fb,_0xfc667a:'5]m!',_0xe3688a:'G5sl',_0x3258d4:0x244,_0x49eab3:'k)te',_0x25b95d:0x2d0,_0x26fd37:'hAoL',_0x53ed6d:0x1e5,_0x16a1cf:'0QMl',_0x4b4ce8:0x1d8,_0x1d4147:0x1c4,_0x116cab:0x23f,_0x4667cc:'k)te',_0x31363c:0x32c,_0x286260:0x2f3,_0x3a7ba1:'I4Rh',_0x1c3bc2:0x31b,_0x159054:0x404,_0x447860:0x1f4,_0x345233:0x380,_0x4e775e:'SX3o',_0x50cc7d:0x251,_0x23078b:0x3ea,_0x497cda:'z[o7',_0x5df6f0:0x29a,_0x344798:'(nUG',_0x4084f6:0x357,_0x526023:'INsS',_0x3672ab:0x3af,_0x2d188f:0x22d,_0x217324:'Ue*B',_0x39bf5e:'J$qU',_0x4fd82f:0x36c,_0x39e7d4:0x2e0,_0x2c2d41:0x23c,_0x112836:0x277,_0x2de8f6:0x2d9,_0x232f10:'vagO',_0x2979e8:0x2f4,_0xc9939e:'ECoi',_0x2c9e74:0x306,_0x3084fb:']l90',_0x1d670a:'1ZEe',_0x231ae0:0x3cb,_0x545b43:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x19925e:0x39b,_0x4968b3:'46ei',_0x1d722b:0x232,_0x193c67:'qpzX',_0x1d1ec3:'d@S!',_0x8f7e0d:0x266,_0x422319:'[XJS',_0xc37989:'XANU',_0x158c05:0x1ed,_0x4dbf08:'1ZEe'},_0x5703db={_0x48898b:0x396,_0x727174:'[XJS',_0x5ec436:0x2cb,_0x46f58a:'hAoL',_0x257814:0x1fb,_0x378d36:'qpzX',_0x43b90e:0x352,_0x1edd5b:'[XJS',_0x1a2988:0x301,_0x4dceab:'h@G*',_0x41afd5:'z[o7',_0x461cf2:'4XjI',_0x11d585:'23mQ',_0x47f9f9:0x255,_0x87cba2:'4XjI',_0x277bd6:0x337,_0xb9f7e7:'eW4C',_0x416072:0x2a4,_0x204507:'vagO',_0x3ebe5d:0x20e},_0x1342da={_0x37e38d:0x26b,_0x1c806a:'H0Z%',_0xb33039:0x32d,_0x211384:'nE[j',_0x4a1cd1:'4XjI',_0x1f65b3:0x2aa,_0x16153c:'1ZEe',_0x55345c:0x3f5,_0x2cc4cf:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x543033:0x269,_0x4a0409:'SX3o',_0x59ef83:0x2d1,_0x4bdb61:'4XjI',_0x5a745d:0x1d4,_0x5573a7:'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x1c2f9e:0x1f9},_0x136b8e={_0x4d1140:'[PlA',_0x5736d5:0x1d0,_0x2671a9:'h@G*',_0x44d634:0x2f6,_0x4a47a2:'46ei',_0x345250:0x1f1,_0xb12ce3:'0QMl',_0x2c583b:0x3dc,_0x4b587c:0x2a8,_0x205ca5:'M0hg',_0x4aa19c:0x2dd,_0x3a7ff6:'5J*Q',_0x29f2cc:'5]m!',_0x2942e4:'4XjI',_0x34e88c:0x22a,_0x2c6998:0x289,_0x47a9d6:0x303,_0x2df132:0x257,_0x59af13:'dOmS',_0x2a0069:0x2b8,_0x1f7015:'Fb)7',_0x980484:0x2b0,_0x433811:'Z[vF',_0x54fb01:0x231,_0x4df7f9:'J$qU',_0x49d7fc:0x422,_0x4f86b0:'eW4C',_0x3eb832:0x33c,_0x40aa1c:'A2@0',_0x56fc8b:0x371,_0x16b1c4:'z[o7',_0x40d6c4:0x20c,_0x5980c1:0x3d0,_0x9aeeb4:0x27f,_0x169c1e:0x1d6,_0x1217c7:'[XJS',_0x3f9f19:0x1f5,_0xc3c805:'Ue*B',_0x19dd52:0x353,_0x25e8de:'WYSz',_0x3ff543:0x3e9,_0x2119cf:'N(R[',_0x7402d8:0x319,_0x3cb998:0x3b3,_0x4c6513:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
},_0x382211={_0x2b93b1:0x3a1,_0x208677:'0QMl',_0x44caf7:0x2fc,_0x3d8ac0:'dOmS'},_0x284791={_0x181dc8:0x410,_0x47f053:'Fznw',_0x50929d:0x1fe,_0x1e2a6e:'s5sw',_0x8e03e7:0x24b,_0x2408c3:'A2@0'},_0x302b16={_0x5e696b:0x26f,_0x574ddc:'5]m!',_0x339921:0x3f2,_0x8aa650:'vagO',_0x39c96f:0x3ac,_0x49618e:0x208,_0x3abd75:'yM@n'},_0x4cb6fa={_0x52c93e:0x3a4,_0x3f8982:0x3a1},_0x28a30d={_0x561326:0x247,_0x1088f9:0x3b5,_0x5406bd:'N(R[',_0x55da1c:']l90'},_0x432a9d={_0x2db5d8:0x1e1,_0x2d116f:'Ro$^',_0x985555:0x2da,_0x3d0de0:'dOmS'},_0x2b8248={_0x5da352:0x27a,_0x1dec08:0x36e},_0x50f397={_0x48e7bc:0x3ab,_0x5de1d2:0x3b6,_0x39b215:'nE[j'},_0x37a612={_0x47159e:0x279,_0x5a21dd:0x3f0,_0x338f6f:']l90',_0x44be60:0x320,_0x1e1a6e:'SX3o'},_0x492ef0={_0x3b475d:0x2ed,_0x2a68ff:0x2cf,_0x41c1c8:'1ZEe'},_0x4e26df={_0x320efc:0x1eb,_0x5a8275:'eW4C',_0x100505:0x2b1,_0x579869:0x375,_0x2107cc:'46ei',_0x400879:0x2c0,_0xe3de36:'I4Rh',_0x59f9f0:0x229,_0x328b3a:'XANU',_0x23579b:0x2b7,_0x1754ee:'hY!n',_0x24e2d9:0x3d3,_0x6a818b:'vagO',_0x35ea94:0x20f,_0x48087f:'ECoi',_0x3335a7:0x382,_0x283a2f:'gg^b',_0x58867d:'7Jqa',_0x1e0de0:0x343,_0x4411ed:0x2e7,_0xe3fc78:'[PlA',_0x4ea85f:'4XjI'},_0x2c3034={_0x528daf:0x24f,_0x450796:'eW4C',_0x4f9a2f:0x1e7,_0x4d6063:'5J*Q',_0x5545b8:0x35e,_0x3f5f7a:'A2@0',_0x252a85:0x25a,_0x47956f:'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
,_0x156f61:0x1e4,_0x31549c:0x2de,_0x2f9f53:'[PlA',_0x5deb6f:0x2ee,_0x1bc219:'k)te',_0x7f4246:0x2be,_0x2bbf70:'WYSz',_0x5c6565:0x426,_0x5a5e13:0x223,_0x1dce5f:0x2bd,_0x32d28a:'nE[j',_0xd25918:0x274,_0x334bf2:'s5sw',_0x3df240:'hY!n',_0x21acb8:0x217,_0x5d785b:0x424,_0x1e0b65:0x41e,_0x36ef49:'1ZEe',_0x8d8e50:0x39f,_0x403574:'hAoL',_0x258994:0x34c,_0x40f6cd:'INsS',_0xd77d75:0x394,_0x50c439:'oOk#',_0x13c3f9:'XANU',_0x43c966:0x42e,_0x4ab783:'4XjI',_0x2afb9f:0x2e5,_0x413f09:0x390,_0x3094a2:'SX3o'},_0x4b279c={_0x4e56f8:0x21c,_0x118ad:'Z[vF'},_0x47c2e8={_0x28567b:0x2ec,_0x92980c:'vagO',_0x5e1169:0x314,_0x1ef4ae:'[PlA',_0x114bd6:'Cqim',_0x5c823c:0x3ca,_0x4b4002:'d@S!',_0x584b72:'ECoi',_0x4411b4:0x3c5,_0x41f54e:0x2f5,_0x5e1dcb:'Fb)7',_0x3ed9a8:0x2c1,_0x2c2ab7:0x36a,_0x2821fa:']l90'},_0x482ff7=_0x35db,_0xd25e58=_0x35db,_0x5414dc=_0x35db;const _0x2f1139=window[_0x482ff7(_0x16120d._0x284c28,_0x16120d._0x31cb51)][_0xd25e58(_0x16120d._0x5f22b1,_0x16120d._0x3f99a7)](window),_0x283ce5=window[_0xd25e58(_0x16120d._0x1563c2,']l90')][_0xd25e58(_0x16120d._0x4d321d,_0x16120d._0x3d5651)](window),_0x498383=window[_0x482ff7(_0x16120d._0x37b516,_0x16120d._0x439621)][_0x5414dc(_0x16120d._0x3f1f43,_0x16120d._0x220f9d)](window),_0x1b0dd6=window[_0x5414dc(_0x16120d._0x12b938,_0x16120d._0x1fd9e9)][_0xd25e58(0x354,_0x16120d._0x693852)](window),_0x507952=_0x5414dc(_0x16120d._0x5b1fd8,_0x16120d._0x2c12c8),_0x390d50=_0xd25e58(0x2c3,_0x16120d._0x489ec0);function _0x5be139(_0x46559c){const _0x1094e1=_0xd25e58,_0x46bcc0=_0xd25e58,_0x580d8e=_0xd25e58;try{window[_0x1094e1(_0x47c2e8._0x28567b,_0x47c2e8._0x92980c)]&&typeof window[_0x1094e1(_0x47c2e8._0x5e1169,_0x47c2e8._0x1ef4ae)][_0x580d8e(0x384,_0x47c2e8._0x114bd6)]===_0x580d8e(_0x47c2e8._0x5c823c,_0x47c2e8._0x4b4002)?window[_0x580d8e(0x258,_0x47c2e8._0x584b72)][_0x1094e1(_0x47c2e8._0x4411b4,'XANU')](JSON[_0x580d8e(_0x47c2e8._0x41f54e,_0x47c2e8._0x5e1dcb)](_0x46559c)):document[_0x580d8e(_0x47c2e8._0x3ed9a8,'5]m!')](new CustomEvent(_0x507952,{'detail':JSON[_0x1094e1(_0x47c2e8._0x2c2ab7,_0x47c2e8._0x2821fa)](_0x46559c)}));}catch(_0x1ea016){}}function _0x2536a9(_0x30b51b){const _0x5949ce=_0x482ff7;_0x5be139({'type':_0x5949ce(_0x4b279c._0x4e56f8,_0x4b279c._0x118ad),'msg':String(_0x30b51b)});}const _0x3715fa={'espOn':!![],'box':!![],'skeleton':!![],'name':!![],'hp':!![],'aimOn':![],'aimFovPx':0xf0,'aimSmooth':0x8,'aimStrength':0x1,'aimMode':_0x5414dc(_0x16120d._0xc6699d,'5J*Q'),'aimBone':0x0,'aimVisibleOnly':!![],'aimExclude':[],'aimHold':_0x482ff7(_0x16120d._0xde7a1,_0x16120d._0x55dae4),'aimKey':'','aimHeld':![],'fastReloadOn':![],'fastReloadLevel':0x28,'fastSwapOn':![],'fastSwapLevel':0x3c,'noRecoilOn':![],'noRecoilLevel':0x64,'noSpreadOn':![],'noSpreadLevel':0x64,'guardFile':_0x482ff7(_0x16120d._0x4fe0ff,_0x16120d._0x275bb5)};let _0x4aa9c3=![],_0x4bf8eb='',_0x2370e0=![],_0x2e5ca3=![],_0x4b36f5=0x2580+0x1568*-0x1+-0x1018,_0x15ff00=![];function _0x54e523(){const _0x176f79=_0x482ff7,_0x1f71d5=_0x482ff7,_0xe9f231=_0x482ff7,_0x2b7c46=new Set();try{for(const _0x1659b9 of performance[_0x176f79(_0x2c3034._0x528daf,_0x2c3034._0x450796)](_0x176f79(_0x2c3034._0x4f9a2f,_0x2c3034._0x4d6063))){const _0x52aeb5=/\\/bundle\\/(pb-guard-[^/?#]+\\.js)(?:[?#]|$)/[_0x1f71d5(_0x2c3034._0x5545b8,_0x2c3034._0x3f5f7a)](_0x1659b9[_0xe9f231(_0x2c3034._0x252a85,_0x2c3034._0x47956f)]||'');if(_0x52aeb5)_0x2b7c46[_0xe9f231(_0x2c3034._0x156f61,'h@G*')](_0x52aeb5[-0x2492+-0x1208+-0x369b*-0x1]);}}catch(_0x364aec){}try{for(const _0x1c0ff3 of document[_0x176f79(_0x2c3034._0x31549c,_0x2c3034._0x2f9f53)](_0x176f79(_0x2c3034._0x5deb6f,_0x2c3034._0x1bc219))){const _0xb9e5d1=/\\/bundle\\/(pb-guard-[^/?#]+\\.js)(?:[?#]|$)/[_0x176f79(_0x2c3034._0x7f4246,_0x2c3034._0x2bbf70)](_0x1c0ff3[_0x1f71d5(_0x2c3034._0x5c6565,'z[o7')]||_0x1c0ff3[_0x1f71d5(0x256,'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)]||'');if(_0xb9e5d1)_0x2b7c46[_0xe9f231(_0x2c3034._0x5a5e13,'Fznw')](_0xb9e5d1[-0xcf8+-0xc58+-0x1*-0x1951]);}}catch(_0x2f92b6){}try{const _0x23ff13=window[Symbol[_0x1f71d5(_0x2c3034._0x1dce5f,_0x2c3034._0x32d28a)](_0xe9f231(_0x2c3034._0xd25918,_0x2c3034._0x334bf2))];if(_0x23ff13&&typeof _0x23ff13[_0x1f71d5(0x397,_0x2c3034._0x47956f)]===_0xe9f231(0x408,_0x2c3034._0x3df240))for(const _0x3bca92 of _0x23ff13[_0x176f79(_0x2c3034._0x21acb8,'G5sl')]()){const _0x3f038a=/bundle\\/(pb-guard-[^/?#]+\\.js)$/[_0x176f79(_0x2c3034._0x5d785b,'23mQ')](String(_0x3bca92));if(_0x3f038a)_0x2b7c46[_0x1f71d5(_0x2c3034._0x1e0b65,'Cqim')](_0x3f038a[-0x43*0x25+0xb4*-0x13+0x170c]);}}catch(_0x19907f){}if(_0x2b7c46[_0x176f79(0x2b2,_0x2c3034._0x36ef49)])_0x4b36f5=performance[_0x1f71d5(_0x2c3034._0x8d8e50,_0x2c3034._0x403574)]();if(!_0x2370e0)return![];if(!_0x2e5ca3&&_0x2b7c46[_0x176f79(_0x2c3034._0x258994,_0x2c3034._0x40f6cd)](_0x3715fa[_0xe9f231(_0x2c3034._0xd77d75,_0x2c3034._0x50c439)])&&!_0x15ff00){_0x15ff00=!![];try{_0x5be139({'type':_0x176f79(0x436,_0x2c3034._0x13c3f9),'msg':_0x3715fa[_0x176f79(_0x2c3034._0x43c966,_0x2c3034._0x4ab783)]});}catch(_0x5ac6e7){}}for(const _0x4fe6d3 of _0x2b7c46)if(_0x4fe6d3!==_0x3715fa[_0x176f79(_0x2c3034._0x2afb9f,'dOmS')]&&!_0x2e5ca3){_0x2e5ca3=!![];try{_0x5be139({'type':_0x1f71d5(_0x2c3034._0x413f09,_0x2c3034._0x3094a2),'msg':_0x4fe6d3});}catch(_0x4ba183){}try{_0x2536a9(_0x1f71d5(0x317,'Fb)7')+_0x4fe6d3);}catch(_0x104f82){}}return _0x2e5ca3;}function _0x4f6e7b(_0x16cb74){const _0x5f01c0=_0x482ff7,_0x3e8228=_0x482ff7,_0x285130=_0x482ff7;if(!_0x16cb74||typeof _0x16cb74!==_0x5f01c0(_0x4e26df._0x320efc,_0x4e26df._0x5a8275))return;const _0x264c03=_0x16cb74;for(const _0x4a5ed3 in _0x3715fa)if(_0x4a5ed3 in _0x264c03)_0x3715fa[_0x4a5ed3]=_0x264c03[_0x4a5ed3];if(typeof _0x264c03[_0x5f01c0(_0x4e26df._0x100505,'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)]===_0x3e8228(0x35b,']l90')&&/^pb-guard-[A-Za-z0-9_-]+\\.js$/[_0x285130(_0x4e26df._0x579869,_0x4e26df._0x2107cc)](_0x264c03[_0x285130(_0x4e26df._0x400879,_0x4e26df._0xe3de36)])){if(_0x264c03[_0x3e8228(_0x4e26df._0x59f9f0,_0x4e26df._0x328b3a)]!==_0x3715fa[_0x3e8228(0x376,'WYSz')])_0x15ff00=![];_0x3715fa[_0x3e8228(_0x4e26df._0x23579b,_0x4e26df._0x1754ee)]=_0x264c03[_0x285130(_0x4e26df._0x24e2d9,_0x4e26df._0x6a818b)];}_0x4aa9c3=!![],_0x2370e0=!![],_0x54e523();const _0x28c2a9=_0x5f01c0(_0x4e26df._0x35ea94,_0x4e26df._0x48087f)+_0x3715fa[_0x285130(_0x4e26df._0x3335a7,_0x4e26df._0x283a2f)]+_0x3e8228(0x332,_0x4e26df._0x58867d)+_0x3715fa[_0x285130(0x2f9,_0x4e26df._0x6a818b)]+'/'+_0x3715fa[_0x5f01c0(_0x4e26df._0x1e0de0,'5]m!')]+_0x5f01c0(_0x4e26df._0x4411ed,_0x4e26df._0xe3fc78)+_0x3715fa[_0x3e8228(0x42e,_0x4e26df._0x4ea85f)];_0x28c2a9!==_0x4bf8eb&&(_0x4bf8eb=_0x28c2a9,_0x2536a9(_0x28c2a9));}document[_0x5414dc(0x23a,_0x16120d._0x11235e)](_0x390d50,_0x59ead9=>{const _0x55b691=_0x482ff7,_0x309188=_0x482ff7;try{_0x4f6e7b(JSON[_0x55b691(_0x492ef0._0x3b475d,'Z[vF')](_0x59ead9[_0x55b691(_0x492ef0._0x2a68ff,_0x492ef0._0x41c1c8)]));}catch(_0x2f0f69){}});try{if(window[_0x5414dc(_0x16120d._0x35532c,_0x16120d._0x186749)])window[_0x5414dc(_0x16120d._0x1f7597,_0x16120d._0x225209)][_0x482ff7(_0x16120d._0x218524,_0x16120d._0x10491a)]=_0x1bb500=>{const _0x22863c=_0x482ff7,_0x187306=_0x482ff7,_0xd9e891=_0x482ff7;try{_0x4f6e7b(typeof _0x1bb500[_0x22863c(_0x37a612._0x47159e,'M0hg')]===_0x22863c(_0x37a612._0x5a21dd,'H0Z%')?JSON[_0x187306(0x27d,'z[o7')](_0x1bb500[_0x187306(0x1f3,_0x37a612._0x338f6f)]):_0x1bb500[_0xd9e891(_0x37a612._0x44be60,_0x37a612._0x1e1a6e)]);}catch(_0x51badc){}};}catch(_0x3ba06a){}_0x54e523();const _0x498baf=_0x283ce5(_0x54e523,0xfd7+-0x2419+0x15d2);try{_0x5be139({'type':_0x5414dc(_0x16120d._0x50fb71,'k)te')});}catch(_0x3f4d5b){}let _0x41ee46=0xcfb+-0xc*-0x1ff+-0x3d*0x9b;const _0x2221d4=_0x283ce5(()=>{const _0x252603=_0xd25e58,_0x5e4b35=_0xd25e58;if(_0x4aa9c3||_0x41ee46>=0x1*-0xaab+-0x112b+-0xdf1*-0x2){if(!_0x4aa9c3&&_0x41ee46>=0x1a*-0x56+-0x9a9+-0x1*-0x1271)_0x2536a9(_0x252603(_0x50f397._0x48e7bc,'46ei'));_0x498383(_0x2221d4);return;}_0x41ee46++;try{_0x5be139({'type':_0x5e4b35(_0x50f397._0x5de1d2,_0x50f397._0x39b215)});}catch(_0x272e9b){}},0x1*0x21e6+-0x33d+-0x293*0xb);String(window[_0xd25e58(0x2c5,_0x16120d._0x2d3df6)][_0x482ff7(_0x16120d._0x2c13d1,_0x16120d._0x22a7e8)]||'')[_0x482ff7(_0x16120d._0x36d22e,_0x16120d._0x5403e1)](_0x5414dc(_0x16120d._0x5755ad,_0x16120d._0x274133))&&_0x2f1139(()=>{const _0x538803=_0x482ff7,_0x53690d=_0x482ff7;if(!_0x2e5ca3&&!_0x4b36f5){_0x2e5ca3=!![];try{_0x5be139({'type':_0x538803(_0x2b8248._0x5da352,'[XJS'),'msg':_0x53690d(_0x2b8248._0x1dec08,'N(R[')});}catch(_0x439128){}}},0x90bf+0xb95b+-0xd4ea);try{const _0x43a7f3=window[_0xd25e58(_0x16120d._0x19d1b3,_0x16120d._0xa25c08)];if(_0x43a7f3){const _0x15204a=_0x5414dc(_0x16120d._0x2ff73f,_0x16120d._0x489ec0);let _0xc56288={};try{const _0x3c6e80=_0x43a7f3[_0x5414dc(_0x16120d._0x328202,_0x16120d._0x40f55e)](_0x15204a);if(_0x3c6e80)_0xc56288=JSON[_0x482ff7(0x3b2,_0x16120d._0x42f533)](_0x3c6e80)||{};}catch(_0x15858e){_0xc56288={};}let _0xf9274c=![];const _0x45c72b=_0x43a7f3[_0xd25e58(_0x16120d._0xe3bfe3,_0x16120d._0x1fa3d0)](_0x5414dc(0x2ae,_0x16120d._0x36a964));_0xc56288[_0xd25e58(_0x16120d._0x1e0ba9,_0x16120d._0x1d7062)]!=='50'&&(_0xc56288[_0x5414dc(0x377,_0x16120d._0x338401)]='50',_0xf9274c=!![]);![_0xd25e58(_0x16120d._0x2446e5,_0x16120d._0xe857d9),_0x5414dc(_0x16120d._0x176008,_0x16120d._0x52adf1),_0x5414dc(0x1cd,_0x16120d._0x334971),_0x482ff7(_0x16120d._0x232af8,_0x16120d._0x5d2564)][_0xd25e58(_0x16120d._0x5e74a9,_0x16120d._0x157060)](_0xc56288[_0x482ff7(_0x16120d._0x30b210,_0x16120d._0x1c0885)])&&(_0xc56288[_0xd25e58(_0x16120d._0x45a896,_0x16120d._0x42f120)]=_0x482ff7(_0x16120d._0x5a2af6,'(nUG'),_0xf9274c=!![]);_0xc56288[_0x5414dc(_0x16120d._0x434f61,_0x16120d._0x439621)]!=='70'&&(_0xc56288[_0xd25e58(_0x16120d._0x169d9b,_0x16120d._0x427fe0)]='70',_0xf9274c=!![]);_0xc56288[_0x482ff7(_0x16120d._0xf71427,_0x16120d._0x45f373)]!==-0x1*0x21cd+-0x2*-0x7f4+0x1*0x1203&&_0xc56288[_0xd25e58(_0x16120d._0x1643a7,'yM8K')]!==-0xcd*-0x11+0x2*-0x7cd+0x239&&(_0xc56288[_0x5414dc(_0x16120d._0x37afc9,_0x16120d._0x338401)]=0x1*-0x1e59+-0x442*0x2+0x2719,_0xf9274c=!![]);(!_0x45c72b||_0xc56288[_0x482ff7(_0x16120d._0x1513e1,_0x16120d._0x5f7cbe)]!==![]||_0xc56288[_0x5414dc(0x3ef,_0x16120d._0x37b9b8)]!==![]||_0xc56288[_0x482ff7(_0x16120d._0x5eedd0,_0x16120d._0x3a16ba)]!==![]||_0xc56288[_0x5414dc(_0x16120d._0x4dfc96,'Fb)7')]!==![]||_0xc56288[_0x482ff7(_0x16120d._0x3e85f0,'Z[vF')]!==![])&&(_0xc56288[_0x482ff7(_0x16120d._0x37afc9,_0x16120d._0x2c12c8)]=_0xc56288[_0x482ff7(_0x16120d._0x84e77b,_0x16120d._0x5526ba)]===0x1526+-0x28f+-0x1279?-0x627+0x2*-0xc22+0x1e89:-0x85a+-0x21ef+0x2a85,_0xc56288[_0xd25e58(0x356,_0x16120d._0x4f7e73)]=![],_0xc56288[_0x5414dc(0x1fc,_0x16120d._0x3583f1)]=![],_0xc56288[_0x5414dc(_0x16120d._0x2a1357,_0x16120d._0x45f373)]=![],_0xc56288[_0xd25e58(_0x16120d._0x3cff53,_0x16120d._0x1fa3d0)]=![],_0xc56288[_0xd25e58(_0x16120d._0x1a4b46,_0x16120d._0x36a964)]=![],_0xf9274c=!![],_0x43a7f3[_0x5414dc(_0x16120d._0x42339e,'5]m!')](_0xd25e58(_0x16120d._0x218fb4,_0x16120d._0x29def7),'1'));if(_0xf9274c)_0x43a7f3[_0x5414dc(_0x16120d._0x2665fc,_0x16120d._0x11235e)](_0x15204a,JSON[_0xd25e58(_0x16120d._0x292cc6,'(nUG')](_0xc56288));}}catch(_0x483515){}if(!String(window[_0x482ff7(_0x16120d._0x3d0441,'INsS')][_0x482ff7(_0x16120d._0x155da0,_0x16120d._0x3eb573)]||'')[_0x5414dc(_0x16120d._0x1ae8a9,_0x16120d._0x1c0885)](_0x482ff7(_0x16120d._0x4612bf,'I4Rh'))){_0x5be139({'type':_0xd25e58(_0x16120d._0x2f5f89,'46ei'),'data':''});return;}let _0x17f253=null,_0x2e0a3c=null,_0x24321d=![],_0x5b7ec4=![],_0x95659c=null,_0x37f3a9=![],_0x3f6cb5=null,_0x559d4f=-(-0x1238+-0x1d*0x57+0x4*0x705),_0x37f665=-0x5*0x77c+-0x1*0x176e+-0x1e6d*-0x2,_0x34f35e=null,_0x46e7a8=null,_0x16ff7c=null,_0x5453cb=null;const _0x16d4b7=_0x3e8e00=>{const _0x2bec82=_0xd25e58,_0x53e4f7=_0xd25e58,_0x56d028=Number(_0x3e8e00);return isFinite(_0x56d028)?Math[_0x2bec82(_0x432a9d._0x2db5d8,_0x432a9d._0x2d116f)](0x320*-0x6+-0x3*-0xb2a+0x25*-0x66,Math[_0x53e4f7(_0x432a9d._0x985555,_0x432a9d._0x3d0de0)](0x2327*-0x1+0x15cb*0x1+-0x1b8*-0x8,_0x56d028)):0x47*0x59+-0x1397*-0x1+-0x2c46;};function _0x52b9f2(_0x511cee){const _0x23fe1e=_0xd25e58,_0x14dcd0=_0xd25e58,_0x2cda0f=_0x511cee[_0x23fe1e(_0x4cb6fa._0x52c93e,'hY!n')];_0x511cee[_0x23fe1e(_0x4cb6fa._0x3f8982,'0QMl')]=function(){const _0x385d25=_0x14dcd0,_0x2f022b=_0x14dcd0,_0xf9a3cb=_0x14dcd0;return _0x17f253=this,_0x511cee[_0x385d25(_0x28a30d._0x561326,'7Jqa')]=_0x2cda0f,_0x2536a9(_0x385d25(_0x28a30d._0x1088f9,_0x28a30d._0x5406bd)),_0x2cda0f[_0x385d25(0x288,_0x28a30d._0x55da1c)](this,arguments);};}function _0xf969cc(_0x1c170b){const _0x1b2e3e=_0x482ff7,_0x5209f2=_0x482ff7,_0x22b2f5=_0x482ff7,_0x4773d0=_0x1c170b[_0x1b2e3e(_0x284791._0x181dc8,_0x284791._0x47f053)],_0x56eecf=_0x1c170b[_0x1b2e3e(_0x284791._0x50929d,'z[o7')],_0x55d794=(_0x4a0382,_0x26924b,_0x157a96)=>{const _0x17a408=_0x1b2e3e,_0x41eda0=_0x1b2e3e,_0x54367b=_0x1b2e3e;return _0x2e0a3c=_0x26924b,_0x1c170b[_0x17a408(_0x302b16._0x5e696b,_0x302b16._0x574ddc)]=_0x4773d0,_0x1c170b[_0x17a408(_0x302b16._0x339921,_0x302b16._0x8aa650)]=_0x56eecf,_0x2536a9(_0x41eda0(_0x302b16._0x39c96f,'Fznw')),_0x4a0382[_0x17a408(_0x302b16._0x49618e,_0x302b16._0x3abd75)](_0x26924b,_0x157a96);};_0x1c170b[_0x1b2e3e(0x26e,_0x284791._0x1e2a6e)]=function(){return _0x55d794(_0x4773d0,this,arguments);},_0x1c170b[_0x22b2f5(_0x284791._0x8e03e7,_0x284791._0x2408c3)]=function(){return _0x55d794(_0x56eecf,this,arguments);};}function _0x1b4809(_0x20aa46){const _0x3b86b1={_0x58311e:'SX3o',_0x5ee094:0x204,_0x5824bc:'d@S!',_0x3b6a5d:0x292,_0x72cacf:'gg^b',_0x190fc6:0x267,_0x139f0c:'INsS'},_0x217305=_0xd25e58,_0x158b0e=_0xd25e58,_0x1340d0=_0x20aa46[_0x217305(_0x382211._0x2b93b1,_0x382211._0x208677)];_0x20aa46[_0x217305(_0x382211._0x44caf7,_0x382211._0x3d8ac0)]=function(){const _0x3d8cae=_0x158b0e,_0x46d645=_0x158b0e,_0x590f73=_0x158b0e;return _0x95659c=this,_0x20aa46[_0x3d8cae(0x351,_0x3b86b1._0x58311e)]=_0x1340d0,_0x3f6cb5=this&&this['ws']||null,_0x559d4f=-(0x21a1+0x1b*0xbc+-0x4*0xd5d),_0x37f665=performance[_0x46d645(_0x3b86b1._0x5ee094,_0x3b86b1._0x5824bc)](),_0x2536a9(_0x46d645(_0x3b86b1._0x3b6a5d,_0x3b86b1._0x72cacf)+!!_0x3f6cb5),_0x1340d0[_0x590f73(_0x3b86b1._0x190fc6,_0x3b86b1._0x139f0c)](this,arguments);};}function _0x327c7b(){const _0x33cd0e=_0x482ff7,_0x12e289=_0x482ff7,_0x4c236c=_0x482ff7;try{if(_0x24321d&&_0x5b7ec4&&_0x37f3a9)return!![];const _0x4fbadc=window[Symbol[_0x33cd0e(0x32e,_0x136b8e._0x4d1140)](_0x33cd0e(_0x136b8e._0x5736d5,_0x136b8e._0x2671a9))];if(!_0x4fbadc||typeof _0x4fbadc[_0x33cd0e(_0x136b8e._0x44d634,_0x136b8e._0x4a47a2)]!==_0x4c236c(_0x136b8e._0x345250,_0x136b8e._0xb12ce3))return![];for(const [_0x2b6acc,_0x140e9e]of _0x4fbadc[_0x12e289(_0x136b8e._0x2c583b,'hY!n')]()){if(!/main/i[_0x12e289(_0x136b8e._0x4b587c,_0x136b8e._0x205ca5)](String(_0x2b6acc))||!_0x140e9e)continue;for(const _0x53a8ca of Object[_0x4c236c(_0x136b8e._0x4aa19c,_0x136b8e._0x3a7ff6)](_0x140e9e)){if(!_0x53a8ca||typeof _0x53a8ca!==_0x33cd0e(0x1f8,_0x136b8e._0x29f2cc)||!_0x53a8ca[_0x12e289(0x39a,_0x136b8e._0x2942e4)])continue;const _0x1cd797=_0x53a8ca[_0x4c236c(_0x136b8e._0x34e88c,'23mQ')];!_0x24321d&&typeof _0x1cd797[_0x33cd0e(0x41a,'d@S!')]===_0x4c236c(_0x136b8e._0x2c6998,'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)&&typeof _0x1cd797[_0x12e289(_0x136b8e._0x47a9d6,'5]m!')]===_0x33cd0e(_0x136b8e._0x2df132,_0x136b8e._0x59af13)&&(_0x24321d=!![],_0x52b9f2(_0x1cd797)),!_0x5b7ec4&&typeof _0x1cd797[_0x33cd0e(_0x136b8e._0x2a0069,_0x136b8e._0x1f7015)]===_0x33cd0e(_0x136b8e._0x980484,_0x136b8e._0x433811)&&typeof _0x1cd797[_0x4c236c(_0x136b8e._0x54fb01,_0x136b8e._0x4df7f9)]===_0x12e289(_0x136b8e._0x49d7fc,_0x136b8e._0x4f86b0)&&(_0x5b7ec4=!![],_0xf969cc(_0x1cd797)),!_0x37f3a9&&typeof _0x1cd797[_0x4c236c(_0x136b8e._0x3eb832,_0x136b8e._0x40aa1c)]===_0x33cd0e(_0x136b8e._0x56fc8b,_0x136b8e._0x16b1c4)&&typeof _0x1cd797[_0x33cd0e(_0x136b8e._0x40d6c4,'23mQ')]===_0x4c236c(_0x136b8e._0x5980c1,_0x136b8e._0x4a47a2)&&typeof _0x1cd797[_0x33cd0e(_0x136b8e._0x9aeeb4,_0x136b8e._0x4df7f9)]===_0x12e289(_0x136b8e._0x169c1e,_0x136b8e._0x1217c7)&&typeof _0x1cd797[_0x12e289(0x3f8,'J$qU')]===_0x33cd0e(_0x136b8e._0x3f9f19,_0x136b8e._0xc3c805)&&typeof _0x1cd797[_0x33cd0e(_0x136b8e._0x19dd52,_0x136b8e._0x25e8de)]===_0x4c236c(_0x136b8e._0x56fc8b,_0x136b8e._0x16b1c4)&&typeof _0x1cd797[_0x12e289(_0x136b8e._0x3ff543,_0x136b8e._0x2119cf)]===_0x33cd0e(_0x136b8e._0x7402d8,_0x136b8e._0x40aa1c)&&(_0x37f3a9=!![],_0x1b4809(_0x1cd797));}}if(_0x24321d&&_0x5b7ec4&&_0x37f3a9)_0x2536a9(_0x4c236c(_0x136b8e._0x3cb998,_0x136b8e._0x4c6513));return _0x24321d&&_0x5b7ec4&&_0x37f3a9;}catch(_0x58e51f){return![];}}function _0x4de450(_0x383a07){const _0x34fc2e=_0x5414dc,_0x4e93b3=_0x5414dc,_0x59d050=_0x5414dc;try{const _0x5f0e84=_0x383a07&&_0x383a07[_0x34fc2e(_0x1342da._0x37e38d,_0x1342da._0x1c806a)]&&_0x383a07[_0x4e93b3(_0x1342da._0xb33039,_0x1342da._0x211384)]!==undefined&&_0x383a07[_0x59d050(0x206,_0x1342da._0x4a1cd1)]!==null?_0x383a07[_0x4e93b3(_0x1342da._0x1f65b3,'I4Rh')][_0x383a07[_0x34fc2e(0x237,_0x1342da._0x16153c)]]:null,_0xdc2fcd=_0x5f0e84&&_0x5f0e84[_0x4e93b3(_0x1342da._0x55345c,_0x1342da._0x2cc4cf)]?_0x5f0e84[_0x4e93b3(_0x1342da._0x543033,_0x1342da._0x4a0409)]:null;if(!_0xdc2fcd)return null;const _0x1bdbc8=_0xdc2fcd[_0x59d050(_0x1342da._0x59ef83,_0x1342da._0x4bdb61)]||{};return{'def':_0xdc2fcd,'rc':_0x1bdbc8[_0x59d050(_0x1342da._0x5a745d,_0x1342da._0x5573a7)]||{},'ext':_0x1bdbc8[_0x4e93b3(_0x1342da._0x1c2f9e,'0QMl')]||{}};}catch(_0x1478ce){return null;}}const _0x8b2a6e={'sens':0.5,'aimS':0x32,'inv':![],'ts':0x0};function _0x128fc2(){const _0x27f1f3=_0xd25e58,_0x26d554=_0xd25e58,_0x228daf=_0xd25e58,_0x32797f=performance[_0x27f1f3(_0x5703db._0x48898b,_0x5703db._0x727174)]();if(_0x32797f-_0x8b2a6e['ts']<-0x205c*-0x1+0x59d*0x2+-0x27ae)return _0x8b2a6e;_0x8b2a6e['ts']=_0x32797f;try{const _0x1c1df5=window[_0x26d554(_0x5703db._0x5ec436,_0x5703db._0x46f58a)],_0x194b1a=_0x1c1df5&&(_0x1c1df5[_0x26d554(_0x5703db._0x257814,_0x5703db._0x378d36)](_0x228daf(_0x5703db._0x43b90e,'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
))||_0x1c1df5[_0x26d554(0x3ee,_0x5703db._0x1edd5b)](_0x27f1f3(_0x5703db._0x1a2988,_0x5703db._0x4dceab))),_0x5e070f=_0x194b1a?JSON[_0x27f1f3(0x27d,_0x5703db._0x41afd5)](_0x194b1a):null;let _0x208192=_0x5e070f?Number(_0x5e070f[_0x228daf(0x2eb,_0x5703db._0x461cf2)]):NaN;if(!isFinite(_0x208192)||_0x208192<=-0x1bf*0x14+-0x26ae*0x1+0x1*0x499a)_0x208192=0x1eed+-0x7ac+-0x1741+0.5;let _0x4dd57a=_0x5e070f?Number(_0x5e070f[_0x26d554(0x39c,_0x5703db._0x11d585)]):NaN;if(!isFinite(_0x4dd57a))_0x4dd57a=0xbe1*0x1+-0xc*-0x2bc+-0x2c7f;_0x8b2a6e[_0x26d554(_0x5703db._0x47f9f9,_0x5703db._0x87cba2)]=_0x208192,_0x8b2a6e[_0x26d554(_0x5703db._0x277bd6,_0x5703db._0xb9f7e7)]=_0x4dd57a,_0x8b2a6e[_0x26d554(_0x5703db._0x416072,_0x5703db._0x204507)]=!!(_0x5e070f&&_0x5e070f[_0x26d554(_0x5703db._0x3ebe5d,'H0Z%')]);}catch(_0xc5f337){}return _0x8b2a6e;}function _0x1cb912(_0x5e7698){const _0x4a3206=_0x5414dc,_0x25c142=_0x5414dc,_0x23f767=_0x5414dc;if(!_0x5e7698||!_0x2e0a3c||!_0x2e0a3c[_0x4a3206(_0x1a8a94._0x5c267d,_0x1a8a94._0x5638b9)])return;try{if(_0x34f35e!==null||_0x3f6cb5){const _0x35f91c=_0x4de450(_0x5e7698);if(_0x35f91c&&_0x35f91c[_0x25c142(_0x1a8a94._0x3628c8,_0x1a8a94._0x3751c7)]['id']!==_0x34f35e){_0x34f35e=_0x35f91c[_0x25c142(_0x1a8a94._0x53598e,_0x1a8a94._0x2a24fa)]['id'];const _0x5b97b6=_0x35f91c['rc'];_0x2536a9(_0x25c142(_0x1a8a94._0x56678e,_0x1a8a94._0x4a45b9)+(_0x35f91c[_0x4a3206(_0x1a8a94._0x276f04,_0x1a8a94._0x3392a3)][_0x25c142(_0x1a8a94._0x495335,_0x1a8a94._0x15ca8f)]||_0x35f91c[_0x23f767(_0x1a8a94._0x33681e,_0x1a8a94._0x30158d)]['id'])+_0x4a3206(_0x1a8a94._0x49e458,_0x1a8a94._0xb2fd94)+_0x35f91c[_0x4a3206(_0x1a8a94._0x1f7e8f,_0x1a8a94._0x3392a3)]['id']+_0x23f767(0x412,_0x1a8a94._0x554aaa)+_0x5b97b6[_0x4a3206(0x278,'M@*8')]+_0x4a3206(_0x1a8a94._0x1a3651,'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)+_0x5b97b6[_0x25c142(_0x1a8a94._0x5c5cb6,'5]m!')]+_0x25c142(0x3b9,_0x1a8a94._0xfc667a)+_0x5b97b6[_0x25c142(0x32f,_0x1a8a94._0xe3688a)]+_0x4a3206(_0x1a8a94._0x3258d4,_0x1a8a94._0x49eab3)+_0x5b97b6[_0x23f767(_0x1a8a94._0x25b95d,_0x1a8a94._0x26fd37)]+_0x23f767(_0x1a8a94._0x53ed6d,_0x1a8a94._0x16a1cf)+_0x5b97b6[_0x4a3206(_0x1a8a94._0x4b4ce8,_0x1a8a94._0x2a24fa)]+_0x23f767(_0x1a8a94._0x1d4147,'yM8K')+_0x5b97b6[_0x23f767(0x3e1,'J$qU')]+_0x25c142(_0x1a8a94._0x116cab,_0x1a8a94._0x4667cc)+_0x35f91c[_0x4a3206(_0x1a8a94._0x31363c,_0x1a8a94._0x2a24fa)][_0x4a3206(0x1da,'5]m!')]+_0x4a3206(0x1f7,'M0hg')+_0x35f91c[_0x23f767(_0x1a8a94._0x286260,_0x1a8a94._0x3a7ba1)][_0x25c142(_0x1a8a94._0x1c3bc2,'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)]+_0x25c142(_0x1a8a94._0x159054,_0x1a8a94._0x15ca8f)+_0x35f91c[_0x4a3206(_0x1a8a94._0x447860,'5J*Q')][_0x25c142(_0x1a8a94._0x345233,_0x1a8a94._0x4e775e)]);}}const _0x15bc84=_0x5e7698[_0x4a3206(_0x1a8a94._0x50cc7d,'H0Z%')],_0x165614=_0x5e7698[_0x4a3206(0x295,'d@S!')];if(typeof _0x15bc84!==_0x23f767(_0x1a8a94._0x23078b,_0x1a8a94._0x497cda)||typeof _0x165614!==_0x23f767(_0x1a8a94._0x5df6f0,_0x1a8a94._0x344798))return;const _0x489167=_0x4de450(_0x5e7698),_0x1f0bb7=_0x489167?_0x489167[_0x4a3206(_0x1a8a94._0x4084f6,_0x1a8a94._0x526023)]['id']:null;if(_0x46e7a8===null||_0x1f0bb7!==_0x5453cb){_0x46e7a8=_0x15bc84,_0x16ff7c=_0x165614,_0x5453cb=_0x1f0bb7;return;}let _0x1f2d67=_0x15bc84-_0x46e7a8,_0x57d3ae=_0x165614-_0x16ff7c;_0x46e7a8=_0x15bc84,_0x16ff7c=_0x165614;if(!_0x3715fa[_0x25c142(_0x1a8a94._0x3672ab,'yM@n')])return;const _0x3bfef0=_0x16d4b7(_0x3715fa[_0x4a3206(_0x1a8a94._0x2d188f,_0x1a8a94._0x217324)])/(0x88*-0x3a+0x1a2f*0x1+0x505);if(!(_0x3bfef0>-0x1eaf+-0x145d+0x9*0x5ac))return;if(!isFinite(_0x1f2d67)||!isFinite(_0x57d3ae)||Math[_0x25c142(0x38c,_0x1a8a94._0x39bf5e)](_0x1f2d67)>0x7e1*0x4+0x712+-0x2682||Math[_0x4a3206(0x420,'yM@n')](_0x57d3ae)>0x1*-0x11b6+-0x1*-0x1657+-0x1*0x48d)return;if(Math[_0x25c142(_0x1a8a94._0x4fd82f,'Fb)7')](_0x1f2d67)<0x1f3*0x4+0x1eea+-0x26b6+0.00001&&Math[_0x25c142(_0x1a8a94._0x39e7d4,'k)te')](_0x57d3ae)<0x1a33+-0x609*-0x1+-0x203c+0.00001)return;const _0x37a13f=_0x128fc2();let _0x40059d=![];try{const _0x3c7d67=typeof _0x5e7698[_0x25c142(_0x1a8a94._0x2c2d41,'H0Z%')]===_0x4a3206(_0x1a8a94._0x112836,_0x1a8a94._0x39bf5e)?_0x5e7698[_0x4a3206(_0x1a8a94._0x2de8f6,_0x1a8a94._0x232f10)](![]):null;_0x40059d=!!(_0x3c7d67?_0x3c7d67[_0x23f767(_0x1a8a94._0x2979e8,_0x1a8a94._0xc9939e)]:_0x5e7698[_0x23f767(_0x1a8a94._0x2c9e74,'s5sw')]??_0x5e7698[_0x4a3206(0x1c8,_0x1a8a94._0x3084fb)]);}catch(_0x312679){}const _0x4289ef=_0x40059d?Math[_0x4a3206(0x224,_0x1a8a94._0x1d670a)](-0x5*-0x61d+0x1a5*-0x4+0x1*-0x17fb,(_0x37a13f[_0x4a3206(_0x1a8a94._0x231ae0,_0x1a8a94._0x545b43)]-(0x25f2+-0x11f4+-0x4f3*0x4))/(0x761*-0x5+-0xf4c+0x344a)):-0x5*-0x73f+0x23c9*-0x1+-0x71,_0x236e80=_0x37a13f[_0x23f767(_0x1a8a94._0x19925e,_0x1a8a94._0x4968b3)]*(-0x9*0x71+-0x9*-0x100+-0x507+0.005)*_0x4289ef;if(!(_0x236e80>0x24c2+-0x1*-0x75b+-0x17*0x1eb+0.000001))return;const _0x2521e9=_0x37a13f[_0x4a3206(_0x1a8a94._0x1d722b,_0x1a8a94._0x193c67)]?-(0x1d28*0x1+0xa02*0x1+0x7d5*-0x5):0x16ab+-0xc85+-0xa25,_0x36f7ab=_0x57d3ae*Math['PI']/(0x19c*-0x12+-0x7*0xe9+0x240b)*_0x3bfef0/_0x236e80,_0xe052ff=_0x1f2d67*Math['PI']/(-0xba7+0x5d*-0x20+-0x17fb*-0x1)*_0x3bfef0/(_0x236e80*_0x2521e9),_0x546d5f=_0x2e0a3c[_0x4a3206(0x3db,_0x1a8a94._0x1d1ec3)];_0x546d5f[_0x4a3206(_0x1a8a94._0x8f7e0d,_0x1a8a94._0xe3688a)]=(_0x546d5f[_0x4a3206(0x280,_0x1a8a94._0x422319)]||0xb52*-0x1+0x1b5f+-0x100d)+_0x36f7ab,_0x546d5f[_0x25c142(0x333,_0x1a8a94._0x26fd37)]=(_0x546d5f[_0x4a3206(0x1e0,_0x1a8a94._0xc37989)]||-0xa55*-0x3+0x120a+-0x3109)+_0xe052ff,_0x546d5f[_0x23f767(_0x1a8a94._0x158c05,_0x1a8a94._0x4dbf08)]=!![];}catch(_0x4dfc6b){}}const _0xaea3a7=_0x283ce5(()=>{const _0x517e5a=_0xd25e58,_0x497f2b=_0xd25e58,_0x40457f=_0xd25e58;try{const _0x12cb6a=String(window[_0x517e5a(_0x7c28bd._0x2c9a20,_0x7c28bd._0x34ba6c)][_0x497f2b(_0x7c28bd._0x463e2d,_0x7c28bd._0x5223a4)]||'')[_0x517e5a(0x2e3,_0x7c28bd._0x3d7a37)](_0x40457f(_0x7c28bd._0x1a5535,'ECoi'));if(_0x12cb6a&&_0x95659c&&_0x95659c['ws']){const _0x2057ce=_0x95659c['ws'];_0x2057ce!==_0x3f6cb5&&(_0x3f6cb5=_0x2057ce,_0x559d4f=-(-0x1175+0xbe2+0x2a*0x22),_0x37f665=performance[_0x517e5a(0x252,_0x7c28bd._0xafaa3b)]());if(_0x2057ce[_0x497f2b(0x42b,_0x7c28bd._0xafaa3b)]!==_0x559d4f)_0x559d4f=_0x2057ce[_0x517e5a(_0x7c28bd._0x4b5609,_0x7c28bd._0xc631d2)],_0x37f665=performance[_0x517e5a(_0x7c28bd._0x1e51f4,'h@G*')]();else performance[_0x40457f(_0x7c28bd._0x16149c,_0x7c28bd._0x4bd15b)]()-_0x37f665>-0x78b*0x4+-0x253c+0x4944&&(_0x37f3a9=![],_0x95659c=null,_0x3f6cb5=null,_0x46e7a8=null,_0x16ff7c=null,_0x5453cb=null,_0x34f35e=null,_0x2536a9(_0x40457f(_0x7c28bd._0x3b3415,_0x7c28bd._0x47e47e)));}_0x327c7b();}catch(_0x5b1caf){}},-0x1f60+-0x5a7*-0x1+-0x1bad*-0x1);function _0x38f694(_0x32eca0,_0x393e25,_0x5c1595){_0x5c1595=_0x5c1595||new Float64Array(-0x2*0x996+0x2304+-0xfc8);for(let _0xc6c14=0x9ca+0xfa3*0x1+0x1*-0x196d;_0xc6c14<-0x2243+0x170c+0xb3b;_0xc6c14++){const _0x8b18e9=_0xc6c14*(-0x92b*-0x4+-0x25dc+0x134);for(let _0x8b69e3=0x73d*0x1+-0xe7+-0x656;_0x8b69e3<0x904+0x1b6b+-0x246b*0x1;_0x8b69e3++)_0x5c1595[_0x8b18e9+_0x8b69e3]=_0x32eca0[_0x8b69e3]*_0x393e25[_0x8b18e9]+_0x32eca0[0x4*0x484+0x1190+-0x8e7*0x4+_0x8b69e3]*_0x393e25[_0x8b18e9+(-0x23ab+-0x5*-0x2ac+0x1650)]+_0x32eca0[-0x2381+0xe04+0x1585+_0x8b69e3]*_0x393e25[_0x8b18e9+(-0x2*-0x8ba+-0x26e5+0x1573)]+_0x32eca0[0x9f7+-0x2*-0xe59+0x5*-0x7b9+_0x8b69e3]*_0x393e25[_0x8b18e9+(0x1b5b+-0x55*-0xb+-0x1eff)];}return _0x5c1595;}const _0x4bd602=new Float64Array(-0x1a67*0x1+-0x21d8+0x3c4f);function _0x1a85bc(_0x556770,_0x350a2a){const _0x1e5110={_0x222eb6:0x290,_0x225c5c:'Ro$^',_0x33e692:0x2d4,_0x4e6dad:'J$qU',_0x2399d2:0x213,_0x1856d1:'Fb)7',_0x4b8bd1:0x304,_0x38142e:'SX3o',_0x12943d:0x38f,_0x4bbcd9:0x212,_0x5c8494:0x405,_0x5d36db:']l90',_0x2996d5:0x338,_0x2acfda:'hY!n'},_0x12b55d=_0xd25e58,_0x1c4fdc=_0xd25e58,_0x55e6ef=_0xd25e58;if(!_0x556770&&!_0x350a2a)return null;const _0xd35a7d=_0x556770||_0x350a2a;if(boneCache[_0x12b55d(_0x222f2a._0xd217c9,_0x222f2a._0x292dbc)](_0xd35a7d)){const _0x45a278=boneCache[_0x1c4fdc(_0x222f2a._0x108315,_0x222f2a._0x5be7c4)](_0xd35a7d);if(!_0x45a278)return null;return _0x45a278;}const _0x568d49=Object[_0x1c4fdc(_0x222f2a._0x38e071,_0x222f2a._0x315b97)](null),_0x49e0de=new Set(),_0x5ea67c=_0x347dbf=>{const _0x227834=_0x1c4fdc,_0x45837f=_0x1c4fdc,_0x5be31d=_0x1c4fdc;if(!_0x347dbf||typeof _0x347dbf!==_0x227834(_0x1e5110._0x222eb6,_0x1e5110._0x225c5c)||_0x49e0de[_0x227834(_0x1e5110._0x33e692,'G5sl')](_0x347dbf))return;_0x49e0de[_0x227834(0x31a,_0x1e5110._0x4e6dad)](_0x347dbf);if(_0x347dbf[_0x227834(_0x1e5110._0x2399d2,_0x1e5110._0x1856d1)]&&_0x347dbf[_0x5be31d(_0x1e5110._0x4b8bd1,_0x1e5110._0x38142e)]&&!_0x568d49[_0x347dbf[_0x5be31d(_0x1e5110._0x12943d,_0x1e5110._0x4e6dad)]])_0x568d49[_0x347dbf[_0x5be31d(_0x1e5110._0x4bbcd9,'Z[vF')]]=_0x347dbf;if(Array[_0x5be31d(_0x1e5110._0x5c8494,_0x1e5110._0x5d36db)](_0x347dbf[_0x5be31d(0x28c,'J$qU')])){for(const _0x235abe of _0x347dbf[_0x227834(_0x1e5110._0x2996d5,_0x1e5110._0x2acfda)])_0x5ea67c(_0x235abe);}};if(_0x556770)_0x5ea67c(_0x556770);if(!_0x568d49[_0x1c4fdc(_0x222f2a._0xac4d14,_0x222f2a._0xaefa47)]&&_0x350a2a&&_0x350a2a!==_0x556770)_0x5ea67c(_0x350a2a);const _0x4f1852=BONE_NAMES[_0x1c4fdc(_0x222f2a._0x17a7b4,_0x222f2a._0x5a85e6)](_0x2dcc7b=>_0x568d49[_0x2dcc7b]||null);return boneCache[_0x12b55d(_0x222f2a._0x3184ab,'SX3o')](_0xd35a7d,_0x4f1852[0x2a9*0xd+0x1b6e+-0x1*0x3e03]?_0x4f1852:null),_0x4f1852[-0x18*0xb3+-0x15af+0x2677*0x1]?_0x4f1852:null;}function _0x1dfdeb(_0x222dea,_0x4deef2){const _0x486df1=_0x5414dc,_0x391e5f=_0x5414dc,_0x2a3f04=_0x5414dc;if(_0x4deef2&&typeof _0x4deef2[_0x486df1(0x3cc,_0x3622bc._0x1984dd)]===_0x486df1(_0x3622bc._0x342eb1,'s5sw')){for(const _0x166756 of _0x4deef2[_0x2a3f04(_0x3622bc._0x5b632f,_0x3622bc._0x2d0411)]())if(_0x166756&&_0x166756[_0x486df1(_0x3622bc._0x1dba15,_0x3622bc._0x59fa50)]===!![]&&(_0x166756[_0x486df1(_0x3622bc._0x49539c,'(nUG')]===-0x10af*-0x1+0x1b6e+-0x2c1d||_0x166756[_0x486df1(_0x3622bc._0x4d4db8,_0x3622bc._0x4b3963)]===0x17f5*-0x1+0x1b8c+-0x2*0x1cb))return _0x166756[_0x2a3f04(_0x3622bc._0x41b91e,'J$qU')];}if(document[_0x391e5f(_0x3622bc._0x2d89f3,_0x3622bc._0x6793ad)](_0x486df1(_0x3622bc._0x16ec07,_0x3622bc._0x31bc95)))return 0x4b*0x53+-0x26b*0x7+-0x764;if(document[_0x2a3f04(_0x3622bc._0x5e9673,'Ro$^')](_0x486df1(0x3a6,_0x3622bc._0x52e990)))return 0x1*-0xf1a+0x85f+0x6bc;return-(-0x5*-0x58b+0x18f3*0x1+0x11*-0x319);}const _0x5018a4=[-0x164*0x11+-0x2f*-0x1f+-0x397*-0x5+0.3,0x1d9+-0x1*0x1b3e+0xc5*0x21+0.8,-0x2*0xd94+-0x4b8+-0x1*-0x1fe1+0.25,0x1*-0x191a+0x1*-0x2a5+0x1bc0+0.6499999999999999],_0x545904=-(-0x1c626+0xf5f2*0x2+-0x3b*-0x3b3),_0x245204=new WeakMap();let _0x1a5081=null,_0x2df3ea=![],_0xd75f04=0xe19+0x4ed+-0x1306;function _0x8aa424(){const _0x3f5a96={_0x17f923:0x25f,_0x335dc2:'INsS',_0x556de0:'qpzX',_0x395726:0x3b8},_0x14133c=_0x5414dc,_0x53e1c8=_0x5414dc,_0x2e687a=_0x5414dc;if(_0x1a5081||_0x2df3ea)return _0x1a5081;if(++_0xd75f04>0x3*-0x6b5+0xd*-0x202+0x1*0x2eed)_0x2df3ea=!![];try{const _0x18c003=[],_0x489474=_0x24a355=>{const _0x538f43=_0x35db,_0x1ecb6f=_0x35db,_0x4ae72c=_0x35db;if(_0x24a355&&typeof _0x24a355===_0x538f43(_0x3f5a96._0x17f923,_0x3f5a96._0x335dc2)&&!_0x18c003[_0x538f43(0x34e,_0x3f5a96._0x556de0)](_0x24a355))_0x18c003[_0x1ecb6f(_0x3f5a96._0x395726,'4XjI')](_0x24a355);};_0x489474(window[_0x14133c(_0xbd63ce._0x12774f,_0xbd63ce._0x3f46cd)]),_0x489474(_0x17f253),_0x489474(_0x2e0a3c);for(const _0x23a23c of[_0x17f253,_0x2e0a3c])_0x23a23c&&(_0x489474(_0x23a23c[_0x53e1c8(_0xbd63ce._0x498ec9,_0xbd63ce._0xccc09)]),_0x489474(_0x23a23c[_0x53e1c8(0x3e5,'h@G*')]),_0x489474(_0x23a23c['me']),_0x489474(_0x23a23c['R']),_0x489474(_0x23a23c[_0x53e1c8(_0xbd63ce._0x5e7ba4,_0xbd63ce._0x19ebf4)]));let _0x3c54ea=null,_0x477264=null,_0x5c8469=null;for(const _0x1d6f20 of _0x18c003)if(!_0x3c54ea&&typeof _0x1d6f20[_0x53e1c8(_0xbd63ce._0xb1c836,_0xbd63ce._0x3b332b)]===_0x53e1c8(_0xbd63ce._0x23d93b,_0xbd63ce._0x18dab4)&&typeof _0x1d6f20[_0x14133c(0x367,_0xbd63ce._0x1c411c)]===_0x2e687a(_0xbd63ce._0x3fb604,_0xbd63ce._0x3b35c5))_0x3c54ea=_0x1d6f20;for(const _0x57e182 of _0x18c003)if(!_0x477264){const _0x220679=_0x57e182['R']||_0x57e182[_0x2e687a(_0xbd63ce._0xc4d0e,_0xbd63ce._0x4b9053)];if(_0x220679&&typeof _0x220679[_0x2e687a(0x327,_0xbd63ce._0x1fbc2b)]===_0x53e1c8(_0xbd63ce._0x1a3da9,_0xbd63ce._0x56caa1))_0x477264=_0x220679;}if(!_0x477264&&_0x3c54ea&&typeof _0x3c54ea[_0x53e1c8(_0xbd63ce._0x2174d9,_0xbd63ce._0x5306dd)]===_0x53e1c8(_0xbd63ce._0x26633f,'5J*Q')&&typeof _0x3c54ea[_0x53e1c8(0x3e3,_0xbd63ce._0x448619)][_0x53e1c8(_0xbd63ce._0x576b33,'WYSz')]===_0x53e1c8(0x38e,_0xbd63ce._0x2629d3))_0x477264=_0x3c54ea[_0x53e1c8(_0xbd63ce._0x572a14,'z[o7')];if(!_0x477264&&window[_0x14133c(_0xbd63ce._0x459fae,'yM@n')]&&typeof window[_0x2e687a(_0xbd63ce._0x59ac37,'yM8K')][_0x53e1c8(_0xbd63ce._0x28f18b,'dOmS')]===_0x2e687a(_0xbd63ce._0x1862e5,_0xbd63ce._0x159e82))_0x477264=window[_0x14133c(_0xbd63ce._0x5a9480,'INsS')];for(const _0x54e822 of _0x18c003)if(!_0x5c8469&&typeof _0x54e822[_0x53e1c8(_0xbd63ce._0x586f62,'Z[vF')]===_0x2e687a(_0xbd63ce._0x451e4c,_0xbd63ce._0x576294))_0x5c8469=_0x54e822[_0x53e1c8(_0xbd63ce._0x3721e1,_0xbd63ce._0x1609bb)];if(_0x3c54ea&&_0x477264)_0x1a5081={'world':_0x3c54ea,'R':_0x477264,'notGlass':_0x5c8469};}catch(_0x5d45f5){}return _0x1a5081;}function _0x207b80(_0x84a412,_0x3c6d0c){const _0x32d0d4=_0x482ff7,_0x34b336=_0x482ff7,_0x119e62=_0x482ff7;if(!_0x84a412)return![];const _0x9f06aa=_0x84a412[_0x32d0d4(_0x6fff7b._0x5e84a4,_0x6fff7b._0x5a0ebc)]&&_0x84a412[_0x32d0d4(0x230,_0x6fff7b._0x2fafdc)][_0x119e62(0x271,'[XJS')]||_0x84a412[_0x32d0d4(_0x6fff7b._0x1c9a4a,'Ue*B')]&&_0x84a412[_0x119e62(_0x6fff7b._0x58f4d9,_0x6fff7b._0x208a7d)][_0x32d0d4(0x265,'5J*Q')]&&_0x84a412[_0x34b336(_0x6fff7b._0x1a544d,'5J*Q')][_0x32d0d4(_0x6fff7b._0x2bcaaa,'d@S!')][_0x32d0d4(0x3fa,_0x6fff7b._0x3df864)];if(_0x9f06aa&&isFinite(_0x9f06aa['x']))return _0x3c6d0c[0x1029+-0x1a0a+0x9e1*0x1]=_0x9f06aa['x'],_0x3c6d0c[-0xdc5+-0xc8d+0x125*0x17]=_0x9f06aa['y'],_0x3c6d0c[0x7*0x407+0x1*0x1223+-0x7*0x69e]=_0x9f06aa['z'],!![];if(_0x84a412[_0x119e62(0x341,_0x6fff7b._0x2fd9a0)]&&isFinite(_0x84a412[_0x32d0d4(_0x6fff7b._0x15e463,_0x6fff7b._0x3f9f92)]['x']))return _0x3c6d0c[-0x1*0x977+0x26bd+0x1*-0x1d46]=_0x84a412[_0x34b336(_0x6fff7b._0x3310ee,_0x6fff7b._0x5b97c2)]['x'],_0x3c6d0c[-0x1*-0x2071+-0x4a1+0x3f*-0x71]=_0x84a412[_0x34b336(_0x6fff7b._0x32aaa5,_0x6fff7b._0xbc02ea)]['y'],_0x3c6d0c[0x2*0xcc1+0x1dc+0x2*-0xdae]=_0x84a412[_0x34b336(_0x6fff7b._0x11a082,_0x6fff7b._0x163513)]['z'],!![];if(isFinite(_0x84a412['x']))return _0x3c6d0c[0x1*-0x53f+0x657*0x4+-0x13*0x10f]=_0x84a412['x'],_0x3c6d0c[0x1*0x2285+-0x1*0x260c+0xe2*0x4]=_0x84a412['y'],_0x3c6d0c[0x24df*-0x1+0x1*0x20c3+-0x20f*-0x2]=_0x84a412['z'],!![];return![];}function _0x589229(_0xa0a675,_0x2ec127,_0x45a41b,_0x15fa98,_0x3289c9,_0x32ad25,_0x52c019){const _0x2ccb5c=_0xd25e58,_0x4b459c=_0xd25e58,_0x29900d=_0xd25e58,_0x2583a1=_0x3289c9-_0x2ec127,_0x21f36b=_0x32ad25-_0x45a41b,_0x585387=_0x52c019-_0x15fa98,_0x1ae65b=Math[_0x2ccb5c(_0x3c9273._0x6790a3,'4XjI')](_0x2583a1,_0x21f36b,_0x585387);if(_0x1ae65b<-0x1*0x491+-0x8bd+0xd4f+0.5)return![];const _0x3533d7=Math[_0x4b459c(_0x3c9273._0x5a4be4,_0x3c9273._0x5b4817)](0x7c3*-0x1+0x1774+-0xfb1+0.05,_0x1ae65b-(-0x16*0xdd+-0x1ef0+-0xb*-0x48a+0.3)),_0x3bd019=_0x2583a1/_0x1ae65b,_0x4f8513=_0x21f36b/_0x1ae65b,_0x2cb57d=_0x585387/_0x1ae65b;try{const _0x51d68a=new _0xa0a675['R'][(_0x29900d(_0x3c9273._0xa1db8,_0x3c9273._0x10d66b))]({'x':_0x2ec127,'y':_0x45a41b,'z':_0x15fa98},{'x':_0x3bd019,'y':_0x4f8513,'z':_0x2cb57d}),_0x3e9bf9=_0xa0a675[_0x2ccb5c(0x361,_0x3c9273._0xd66060)][_0x29900d(_0x3c9273._0x5e6f31,_0x3c9273._0x5ee95d)](_0x51d68a,_0x3533d7,!![],undefined,_0x545904,undefined,undefined,_0xa0a675[_0x2ccb5c(0x2a7,_0x3c9273._0x64a709)]||undefined);return!!_0x3e9bf9;}catch(_0x4a120e){try{const _0x1bbaf1=Math[_0x4b459c(_0x3c9273._0xd9f236,'dOmS')](0x79f+0x3*-0x151+-0x3ac+0.6,_0x1ae65b*(-0x66a*-0x2+0x1ed3+-0x95*0x4b+0.5)),_0x5b45a8=new _0xa0a675['R'][(_0x29900d(_0x3c9273._0x513d25,_0x3c9273._0x40462c))]({'x':_0x2ec127+_0x3bd019*_0x1bbaf1,'y':_0x45a41b+_0x4f8513*_0x1bbaf1,'z':_0x15fa98+_0x2cb57d*_0x1bbaf1},{'x':_0x3bd019,'y':_0x4f8513,'z':_0x2cb57d});return!!_0xa0a675[_0x4b459c(_0x3c9273._0x496607,_0x3c9273._0x4b455f)][_0x29900d(_0x3c9273._0x39378d,'s5sw')](_0x5b45a8,Math[_0x2ccb5c(_0x3c9273._0x432a46,_0x3c9273._0x51ebb5)](0x5*0xbd+-0x1dd7*0x1+0x1a26+0.05,_0x1ae65b-_0x1bbaf1-(0x1a4+0x2223+0x23c7*-0x1+0.3)),!![]);}catch(_0x35924b){return!![];}}}function _0x517b7b(_0x4d5774,_0x5b46e3,_0x3ebc68,_0x3feb47){const _0x54380d=_0x5414dc,_0x53eed7=_0x5414dc,_0x3e54cc=_0x5414dc;if(!_0x3715fa[_0x54380d(_0x34e7fd._0xa9476b,'5J*Q')])return!![];const _0x3e3f11=performance[_0x53eed7(_0x34e7fd._0x8c0756,_0x34e7fd._0x331a6e)](),_0xe8a3e=_0x245204[_0x53eed7(0x246,_0x34e7fd._0xaf623f)](_0x4d5774);if(_0xe8a3e&&_0x3e3f11-_0xe8a3e['t']<0x2482+-0x271+-0x21d5)return _0xe8a3e['v'];let _0x1036a8=![];const _0x512762=_0x8aa424(),_0x1ef252=_0x2e0a3c&&_0x2e0a3c[_0x54380d(_0x34e7fd._0x258c4b,_0x34e7fd._0x3cadfb)]||_0x17f253&&_0x17f253[_0x54380d(0x241,_0x34e7fd._0xaf623f)],_0x3ec7cf=_0x1ef252&&_0x1ef252[_0x3e54cc(_0x34e7fd._0x392203,_0x34e7fd._0x342ade)],_0x1435b1=[0xbf5+0x21be+-0x2db3,0x1efc+-0x95*-0xb+-0x233*0x11,-0x1290+-0x1*-0x439+0xe57*0x1];if(_0x512762&&_0x3ec7cf&&isFinite(_0x3ec7cf['x'])&&_0x207b80(_0x4d5774,_0x1435b1))for(const _0x3bb5f5 of _0x5018a4){if(!_0x589229(_0x512762,_0x3ec7cf['x'],_0x3ec7cf['y'],_0x3ec7cf['z'],_0x1435b1[-0x6b*0x47+0x13ea+0x9c3],_0x1435b1[-0x1*0xf2a+0x1*0x22fe+0x1d*-0xaf]+_0x3bb5f5,_0x1435b1[0x146*-0xe+-0x44c+0x1622])){_0x1036a8=!![];break;}}else _0x4d5774&&_0x4d5774[_0x54380d(_0x34e7fd._0x363dc3,_0x34e7fd._0x30d8c4)]===![]&&(_0x1036a8=!![]);return _0x245204[_0x53eed7(_0x34e7fd._0x34c3e6,_0x34e7fd._0x30d8c4)](_0x4d5774,{'t':_0x3e3f11,'v':_0x1036a8}),_0x1036a8;}let _0x472145=![];function _0x536d96(_0x13f147){const _0x57e88b=_0x5414dc,_0x3825ba=_0x5414dc,_0x3724e6=_0x5414dc;if(_0x472145)return;_0x8aa424();if(!_0x1a5081&&_0xd75f04<0xe*0x40+0x1cf3*0x1+-0x206b)return;_0x472145=!![];try{const _0x3914c0=(_0x924318,_0x4bd03d)=>_0x924318&&typeof _0x924318[_0x4bd03d]===_0x57e88b(0x2c2,'gg^b')?-0x5d4+-0x23a5+0x14bd*0x2:0x841+0x23a4+0x11*-0x295,_0x4cf7ef=_0x8aa424();_0x2536a9(_0x57e88b(_0x539e76._0x506a3e,_0x539e76._0x7782d7)+Object[_0x57e88b(0x318,'46ei')](_0x17f253||{})[_0x3825ba(0x2cc,_0x539e76._0x27d30f)](',')+_0x3724e6(_0x539e76._0x2a0f63,_0x539e76._0x3f4439)+Object[_0x57e88b(0x435,_0x539e76._0x4cb9e6)](_0x2e0a3c||{})[_0x3825ba(0x370,_0x539e76._0x75dec0)](',')+']'),_0x2536a9(_0x3724e6(_0x539e76._0xc6d098,_0x539e76._0x4c265c)+_0x3914c0(_0x17f253,_0x3825ba(_0x539e76._0x5cc4d7,_0x539e76._0x242f30))+_0x57e88b(_0x539e76._0x3ff91c,_0x539e76._0x3d9468)+_0x3914c0(_0x17f253&&_0x17f253[_0x3724e6(_0x539e76._0x1a74a3,'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)],_0x3825ba(0x26c,_0x539e76._0x469efd))+_0x57e88b(_0x539e76._0x188fec,_0x539e76._0x2fb530)+_0x3914c0(_0x2e0a3c&&_0x2e0a3c[_0x3724e6(0x411,_0x539e76._0x4761a8)],_0x3724e6(_0x539e76._0x42e096,_0x539e76._0x5404e1))+_0x3825ba(0x328,_0x539e76._0x3cb3a8)+!!(_0x17f253&&_0x17f253['R'])+_0x57e88b(_0x539e76._0x127ef2,_0x539e76._0x236d92)+!!(_0x2e0a3c&&_0x2e0a3c[_0x57e88b(_0x539e76._0x23bfa5,'M0hg')])+_0x3724e6(_0x539e76._0xa19944,_0x539e76._0x28a929)+_0x3914c0(_0x17f253,_0x3724e6(_0x539e76._0x184120,'s5sw'))+_0x57e88b(_0x539e76._0x141d07,_0x539e76._0x5404e1)+!!window[_0x3825ba(_0x539e76._0x2a60ba,_0x539e76._0x3d9468)]+_0x3825ba(_0x539e76._0x19be26,'Fb)7')+!!window[_0x57e88b(_0x539e76._0x318189,'k)te')]);const _0x18cded=_0x4cf7ef&&_0x4cf7ef['R'];_0x2536a9(_0x3724e6(_0x539e76._0x207b36,_0x539e76._0x1328f9)+!!_0x4cf7ef+_0x3825ba(_0x539e76._0x32a5d6,_0x539e76._0x5cb50e)+(_0x18cded&&typeof _0x18cded[_0x3825ba(_0x539e76._0x2c7bb1,_0x539e76._0xcd4867)]===_0x3724e6(_0x539e76._0x5da73b,_0x539e76._0x44275c))+_0x3825ba(_0x539e76._0x55edc6,_0x539e76._0x3cb3a8)+!!(_0x4cf7ef&&_0x4cf7ef[_0x3724e6(0x308,_0x539e76._0x35886f)])+_0x3825ba(_0x539e76._0x452d32,_0x539e76._0x17044e)+!!(_0x4cf7ef&&_0x4cf7ef[_0x3825ba(0x378,_0x539e76._0x4380de)])+(_0x4cf7ef&&_0x4cf7ef[_0x3724e6(_0x539e76._0x3432c7,_0x539e76._0x5e8940)]?_0x3724e6(_0x539e76._0x20aca5,'Z[vF')+_0x4cf7ef[_0x57e88b(_0x539e76._0x74a5cf,'s5sw')][_0x3724e6(_0x539e76._0x1b7306,_0x539e76._0xc6eb33)]:''));const _0x454e11=_0x2e0a3c&&_0x2e0a3c[_0x3825ba(_0x539e76._0x14e698,_0x539e76._0xc6eb33)];_0x2536a9(_0x57e88b(_0x539e76._0x4b0713,_0x539e76._0x4761a8)+(_0x454e11&&_0x454e11[_0x3724e6(_0x539e76._0x3fc3b5,_0x539e76._0x5404e1)]?_0x454e11[_0x3825ba(_0x539e76._0x32459e,_0x539e76._0x3b7074)]['x'][_0x3724e6(_0x539e76._0x38da06,_0x539e76._0xdf0d30)](-0x64c+0x10*0x156+0x1*-0xf12)+','+_0x454e11[_0x3724e6(_0x539e76._0x34d430,_0x539e76._0x46cde7)]['y'][_0x3724e6(0x313,_0x539e76._0x207d8d)](0x1*-0x1cfd+0x1ee3*-0x1+-0x13f6*-0x3)+','+_0x454e11[_0x3825ba(_0x539e76._0x2e254a,'oOk#')]['z'][_0x3724e6(0x2ce,_0x539e76._0x709b45)](-0x155e+0xb*-0x29b+0x3209):_0x57e88b(0x1e2,_0x539e76._0x577203))+_0x3825ba(_0x539e76._0x1a210b,_0x539e76._0x41e4cb)+!!(_0x454e11&&_0x454e11[_0x57e88b(_0x539e76._0x38c658,'5]m!')]&&_0x454e11[_0x3724e6(_0x539e76._0x3ade00,_0x539e76._0x3f0b03)][_0x57e88b(_0x539e76._0x206560,_0x539e76._0x236d92)]));if(_0x13f147)_0x2536a9(_0x57e88b(_0x539e76._0x1eaa30,_0x539e76._0x4a0545)+Object[_0x3825ba(_0x539e76._0x57c98f,_0x539e76._0xb77ef3)](_0x13f147)[_0x3724e6(_0x539e76._0x1db481,_0x539e76._0xb77ef3)](',')+_0x3724e6(_0x539e76._0x391f2b,_0x539e76._0x13e6a2)+_0x13f147[_0x57e88b(_0x539e76._0x4d18e1,_0x539e76._0x3f8409)]+_0x3724e6(0x1ff,_0x539e76._0x3f8409)+!!(_0x13f147[_0x57e88b(_0x539e76._0x588857,_0x539e76._0x85d24b)]&&_0x13f147[_0x3825ba(_0x539e76._0x1c5eda,_0x539e76._0x4ced6d)][_0x3724e6(0x28a,_0x539e76._0x4c265c)])+_0x57e88b(_0x539e76._0x27180f,_0x539e76._0x197129)+!!(_0x13f147[_0x57e88b(_0x539e76._0x10aec8,_0x539e76._0x274399)]&&_0x13f147[_0x57e88b(_0x539e76._0x3fbc07,_0x539e76._0x9a08b5)][_0x3825ba(0x395,'yM@n')]&&_0x13f147[_0x57e88b(0x362,'d@S!')][_0x3724e6(_0x539e76._0x4cf96a,_0x539e76._0x24bb0c)][_0x3825ba(_0x539e76._0x58d6f8,_0x539e76._0x46fe06)])+_0x57e88b(_0x539e76._0x402d3f,_0x539e76._0x3f8409)+!!_0x13f147[_0x3825ba(_0x539e76._0x360162,_0x539e76._0x13e6a2)]);}catch(_0xda59fe){_0x2536a9(_0x3825ba(0x305,_0x539e76._0x438177)+_0xda59fe);}}const _0x5381c0=/fire|shoot|attack|trigger/i;let _0x1d8850=![],_0x394171=![];function _0x3045d1(_0x4195d5){const _0x3a94ef=_0x5414dc,_0x394b4c=_0x5414dc,_0xc26208=_0x5414dc;for(let _0x55a7ad=_0x4195d5;_0x55a7ad&&_0x55a7ad[_0x3a94ef(_0x51b0c3._0x414462,_0x51b0c3._0x495cc4)]===0x1*0x713+0x1bc5+0x3df*-0x9;_0x55a7ad=_0x55a7ad[_0x394b4c(_0x51b0c3._0xeabbe7,_0x51b0c3._0x521f96)]){const _0x15d780=typeof _0x55a7ad[_0xc26208(_0x51b0c3._0x27101d,_0x51b0c3._0xec3020)]===_0x3a94ef(_0x51b0c3._0x4c81fe,_0x51b0c3._0x15b108)?_0x55a7ad[_0xc26208(_0x51b0c3._0x2bc4f5,_0x51b0c3._0x270dd6)]:'';if(_0x15d780[_0x394b4c(_0x51b0c3._0x36543c,'5J*Q')](_0x3a94ef(0x39e,'G5sl'))||_0x5381c0[_0x394b4c(_0x51b0c3._0x558555,_0x51b0c3._0x37f4f4)](_0x55a7ad['id']||'')||_0x5381c0[_0x3a94ef(_0x51b0c3._0x5a85ae,_0x51b0c3._0x3c1b99)](_0x15d780)||_0x55a7ad[_0x394b4c(_0x51b0c3._0x59e75f,'5J*Q')]&&_0x5381c0[_0x394b4c(_0x51b0c3._0x23a4e6,'ECoi')](_0x55a7ad[_0xc26208(_0x51b0c3._0x20f642,_0x51b0c3._0x2e41a3)](_0x3a94ef(0x216,'H0Z%'))||''))return!![];}return![];}const _0x22fba8=_0x30529c=>_0x1ee9d0=>{const _0x1ca0c7=_0xd25e58;if(_0x3045d1(_0x1ee9d0[_0x1ca0c7(_0x294779._0x45d423,_0x294779._0x1ec702)]))_0x1d8850=_0x30529c;};window[_0x482ff7(_0x16120d._0x1f4671,_0x16120d._0x1fa3d0)](_0x482ff7(0x33f,_0x16120d._0x4ec753),_0x22fba8(!![]),!![]),window[_0x482ff7(0x23a,_0x16120d._0x11235e)](_0x482ff7(_0x16120d._0x3d824a,'Fznw'),_0x22fba8(![]),!![]),window[_0x5414dc(_0x16120d._0x2077b1,_0x16120d._0x209a41)](_0x5414dc(_0x16120d._0x467d89,'4DO4'),_0x22fba8(![]),!![]),window[_0x482ff7(0x3d1,_0x16120d._0xe857d9)](_0x5414dc(_0x16120d._0x117a3b,'[XJS'),_0x22fba8(!![]),!![]),window[_0xd25e58(0x3c0,'s5sw')](_0x482ff7(_0x16120d._0x3f4191,'Cqim'),_0x22fba8(![]),!![]);let _0x2f247d=-0x1573+0x26df+-0x5*0x37c,_0x419e59=![];window[_0x5414dc(_0x16120d._0x1f886c,_0x16120d._0x3eb573)](_0x5414dc(_0x16120d._0x2ba1f5,_0x16120d._0x3c1dc7),_0x2c003e=>{const _0x2e92ed=_0xd25e58,_0x1e744=_0xd25e58,_0x5f2a42=_0xd25e58;if(_0x3715fa[_0x2e92ed(0x21e,'sLA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)]&&_0x2c003e[_0x1e744(_0x5d21b2._0x1671b1,_0x5d21b2._0x7c8195)]===_0x3715fa[_0x1e744(_0x5d21b2._0x16d97d,_0x5d21b2._0x14450f)])_0x394171=!![];}),window[_0x5414dc(_0x16120d._0x496ac8,_0x16120d._0x4286ba)](_0x5414dc(_0x16120d._0x8b84d4,_0x16120d._0x2019aa),_0xf92150=>{const _0x3dea80=_0xd25e58,_0x347dd9=_0xd25e58,_0x5d4e57=_0xd25e58;if(_0x3715fa[_0x3dea80(0x438,_0x28f957._0x57a386)]&&_0xf92150[_0x3dea80(_0x28f957._0x2d748a,_0x28f957._0x8afa75)]===_0x3715fa[_0x5d4e57(_0x28f957._0x18ea5d,'5]m!')])_0x394171=![];});function _0x4c67e4(){const _0x277a36=_0xd25e58,_0x37c5d3=_0xd25e58,_0x391141=_0xd25e58;if(!_0x3715fa[_0x277a36(_0x2e9ec8._0x3458eb,'4DO4')])return![];if(_0x3715fa[_0x277a36(0x430,_0x2e9ec8._0x329c68)]===_0x37c5d3(_0x2e9ec8._0x3f8667,'A2@0'))return _0x1d8850||_0x419e59;if(_0x3715fa[_0x37c5d3(0x297,_0x2e9ec8._0x534840)]===_0x37c5d3(_0x2e9ec8._0x16a0d2,_0x2e9ec8._0x59b95c))return _0x3715fa[_0x37c5d3(_0x2e9ec8._0x5bc6d5,'J$qU')]||_0x394171;return!![];}const _0x53e0f1=new TextEncoder(),_0xbf4a47=new Map();let _0x36bf25=-0x35*0x1a+0xd*-0x20f+0xab7*0x3,_0x125da7=null,_0x33f6ce=-(0x2*-0x8aa+0xc4*-0x8+0x1775),_0x2a0422=![],_0xc2b28b=-0x1*0x147+0xbb2+-0x379*0x3,_0x90af8a=![],_0x4773a2=-0x11a2+0x13da+0x11c*-0x2,_0x1775b9=![];function _0x29a94e(){const _0x1c8b8a=_0x482ff7,_0x3b9142=_0x482ff7,_0x83f31f=_0x482ff7;if(_0x2e5ca3){try{_0x5be139({'type':_0x1c8b8a(_0x540aef._0x38b0e5,'INsS'),'data':''});}catch(_0x1bd776){}return;}if(!String(window[_0x3b9142(_0x540aef._0x3fe6fc,_0x540aef._0xf60aae)][_0x83f31f(0x218,_0x540aef._0x26aa5e)]||'')[_0x83f31f(_0x540aef._0x4e97cd,_0x540aef._0x2f3f60)](_0x3b9142(_0x540aef._0xcc0936,_0x540aef._0x444de8))){_0x5be139({'type':_0x1c8b8a(_0x540aef._0x100a21,_0x540aef._0x279bba),'data':''}),_0x2f1139(_0x29a94e,-0x5e*-0x16+0x202f+-0x264f);return;}if(!_0x17f253||!_0x2e0a3c){_0x2f1139(_0x29a94e,0xe81+0x1*0x1413+-0x219a);return;}_0x1b0dd6(_0x29a94e);try{const _0x315bc9=performance[_0x1c8b8a(0x30a,_0x540aef._0x57b94a)]();if(_0x3f6cb5)try{_0x1cb912(_0x3f6cb5);}catch(_0x15f69d){!_0x1775b9&&(_0x1775b9=!![],_0x2536a9(_0x1c8b8a(_0x540aef._0x5b7045,_0x540aef._0x2ebbe1)+_0x15f69d));}const _0xe77801=_0x315bc9-_0x36bf25>=-0x26b5+0x1f86+0x73f;if(_0x315bc9-_0x2f247d>=-0x15b6*-0x1+0x75a+0x72b*-0x4){_0x2f247d=_0x315bc9;try{_0x419e59=!!document[_0x83f31f(_0x540aef._0x130da2,'WYSz')](_0x83f31f(_0x540aef._0x29b10a,_0x540aef._0x4ab1da));}catch(_0x53381f){}}const _0x3da050=_0x4c67e4();if(!_0xe77801&&!_0x3da050)return;const _0x52a6dc=_0x2e0a3c[_0x3b9142(_0x540aef._0x552c67,_0x540aef._0x4786c9)];if(!_0x52a6dc||!_0x52a6dc[_0x1c8b8a(_0x540aef._0x105226,_0x540aef._0x18d1d7)]||!_0x52a6dc[_0x83f31f(_0x540aef._0x53eede,'I4Rh')]||!_0x52a6dc[_0x83f31f(_0x540aef._0x4bab60,'0QMl')])return;const _0x10bdb3=_0x38f694(_0x52a6dc[_0x3b9142(_0x540aef._0x1f2410,'oOk#')][_0x1c8b8a(_0x540aef._0x3c118d,_0x540aef._0x90df46)],_0x52a6dc[_0x83f31f(0x3ba,_0x540aef._0x3cc789)][_0x1c8b8a(0x379,_0x540aef._0x4eccc7)],_0x4bd602),_0x80e29=_0x52a6dc[_0x83f31f(_0x540aef._0x1d9970,_0x540aef._0x169767)]||{'x':0x0,'y':0x0,'z':0x0},_0x209ef8=innerWidth,_0x23d023=innerHeight,_0x4b77ec=_0x209ef8/(0x13a1*0x1+-0x1*-0x761+0x1b*-0x100),_0x5bcf80=_0x23d023/(-0xfbb*0x1+0x204d+0xa*-0x1a8),_0x4f4613=(_0x1ac41,_0x129b28,_0x4c7569)=>{const _0x2c99fd=_0x10bdb3[0x1ec+0x6d1*-0x3+0x128a]*_0x1ac41+_0x10bdb3[-0xaca+0x1715+-0xc44]*_0x129b28+_0x10bdb3[-0x226b+0x1*0x1c1f+0x657]*_0x4c7569+_0x10bdb3[-0x8d*0x25+0x1304+0x16c];if(_0x2c99fd<=-0x223d+-0x52f*-0x5+0x1e*0x47+0.01)return null;return[(_0x10bdb3[-0x1fab+0x3*-0xa4+0x2197]*_0x1ac41+_0x10bdb3[-0x34*0x9d+0x161*-0x12+-0x1*-0x38ba]*_0x129b28+_0x10bdb3[-0x5c3+0x1*-0x3f1+0x9bc]*_0x4c7569+_0x10bdb3[-0x18*-0x3d+-0x74*-0x9+-0x9c0])/_0x2c99fd*(-0xbb2+0x1*-0x1f76+0x2b28+0.5)*_0x209ef8+(0x11e2+0x1f7e+-0x3160+0.5)*_0x209ef8,(-0x1*-0x83e+0x6e3*0x1+-0x50b*0x3+0.5-(_0x10bdb3[-0x16*0x199+0x1780*0x1+0xba7*0x1]*_0x1ac41+_0x10bdb3[-0x43a+0xc4b+-0x80c]*_0x129b28+_0x10bdb3[0x44*-0x43+0xd2e+0x1*0x4a7]*_0x4c7569+_0x10bdb3[0x1e06+0x2632*0x1+-0x442b])/_0x2c99fd*(-0x1*-0x1be+0x1813+-0x19d1+0.5))*_0x23d023];};(_0x125da7!==_0x17f253||_0x33f6ce===-(0x1*0x26ab+-0x4df+-0xd3*0x29))&&(_0x125da7=_0x17f253,_0x33f6ce=_0x1dfdeb(_0x17f253[_0x1c8b8a(_0x540aef._0x27e84a,_0x540aef._0x5de87b)],_0x17f253[_0x1c8b8a(_0x540aef._0x5366fc,_0x540aef._0x3a5db6)]));const _0x56b343=_0x33f6ce,_0x4dbf5c=_0x56b343===-0x2066+-0x69a+0x9c0*0x4?-0x1*-0x1777+0x2356+-0x3acd:_0x56b343===0x138b*-0x1+-0x4*-0x26b+-0x2*-0x4f0?0x3aa*0xa+0x1b82+-0x4025:-(0x25f1+-0x2*-0xf87+-0x44fe*0x1),_0x5387d8=[],_0x590578=_0x17f253[_0x1c8b8a(_0x540aef._0x1a1736,'Ue*B')],_0x4e6032=_0x3715fa[_0x1c8b8a(_0x540aef._0x1eb339,_0x540aef._0x307c45)]===_0x83f31f(_0x540aef._0x32ac63,_0x540aef._0x2ebbe1)?[(Number(_0x3715fa[_0x83f31f(_0x540aef._0x17d079,_0x540aef._0x527ac1)])|0x2475+-0x3d3+0x1051*-0x2)>=0x2*0x113f+-0x131*-0xb+-0x2f99*0x1&&(Number(_0x3715fa[_0x83f31f(_0x540aef._0x476326,_0x540aef._0x5b9e6c)])|0x269+0x2224+-0x248d)<-0x18c1*-0x1+-0x25fc+0x5c*0x25?Number(_0x3715fa[_0x1c8b8a(_0x540aef._0x378ad8,_0x540aef._0x1e6ff0)])|0x240d*0x1+0x5*-0x427+0x2*-0x7a5:-0x8b*-0x1f+-0x193*-0x17+-0x350a]:BONE_NAMES[_0x1c8b8a(0x386,'INsS')]((_0x1def82,_0x562da2)=>_0x562da2)[_0x83f31f(_0x540aef._0x22ae8a,_0x540aef._0x90df46)](_0x4e8121=>!_0x3715fa[_0x1c8b8a(0x238,'M0hg')][_0x3b9142(0x34d,'WYSz')](_0x4e8121));let _0x3c1bca=null,_0x1bff67=_0x3715fa[_0x83f31f(_0x540aef._0x164aab,'[XJS')]*_0x3715fa[_0x3b9142(0x3bc,_0x540aef._0x63f9b5)];if(_0x590578&&typeof _0x590578[_0x3b9142(_0x540aef._0x1abd6d,_0x540aef._0x165ace)]===_0x3b9142(0x398,_0x540aef._0x230f09))for(const [_0x3b2030,_0x343f6c]of _0x590578[_0x3b9142(_0x540aef._0x47e11d,_0x540aef._0x1d1492)]()){if(!_0x343f6c||!_0x343f6c[_0x1c8b8a(_0x540aef._0x307142,'M@*8')]||_0x343f6c['hp']<=0x13c6*-0x1+-0x275*-0x7+0x1*0x293)continue;if(_0x343f6c[_0x83f31f(_0x540aef._0x174a2b,_0x540aef._0x2eb5a6)]===_0x3b9142(0x263,_0x540aef._0x19d296)||_0x343f6c[_0x1c8b8a(_0x540aef._0x53d200,_0x540aef._0x5de87b)]||_0x343f6c[_0x1c8b8a(_0x540aef._0x3f6605,_0x540aef._0x341221)]||_0x343f6c[_0x1c8b8a(_0x540aef._0x4b2369,_0x540aef._0x4ab1da)]||_0x343f6c[_0x83f31f(_0x540aef._0x38ac8c,_0x540aef._0x3a5db6)]||_0x343f6c['me'])continue;const _0x11d968=_0x343f6c[_0x1c8b8a(_0x540aef._0x6684c2,_0x540aef._0x63f9b5)]===0x2102+0x1*0x1f27+0x4029*-0x1||_0x343f6c[_0x3b9142(0x322,'Ue*B')]===-0x1*0x24e9+-0x14a9+0x3993?_0x343f6c[_0x3b9142(_0x540aef._0x3314ee,_0x540aef._0x889d9)]:-(0x1d70+0x1d7d+-0x3aec),_0x5cec28=_0x56b343===-(-0x1*-0x20e3+0xd4*-0x2b+0x2ba*0x1)||_0x11d968===-(0x1145*-0x1+-0x2*0x8a6+0x2292)?0x1351+0xfe0+-0x232f:_0x11d968===_0x56b343?-0x134f+-0x799*-0x2+0x41d:0xb1*0x22+0x1732+-0x2eb3,_0x560d44=_0x343f6c[_0x1c8b8a(_0x540aef._0x31be50,_0x540aef._0x2f3f60)]===![]||_0x343f6c[_0x1c8b8a(_0x540aef._0xe432af,_0x540aef._0x309dd5)]===![]||_0x343f6c[_0x83f31f(_0x540aef._0x5c96ac,'Fznw')]===![]||_0x343f6c[_0x3b9142(_0x540aef._0x1c69c6,'k)te')]===!![]||_0x343f6c[_0x83f31f(_0x540aef._0x32610b,_0x540aef._0x5d4d29)]===!![],_0x4deec8=_0x560d44?-0xb64+0x1a9*0x2+0x812:0x32a*-0x4+0xbdf+0xd0;if(!_0x90af8a&&_0x5cec28===0x30c+0x1f17+-0x2222){_0x90af8a=!![];try{_0x2536a9(_0x3b9142(0x33d,_0x540aef._0x18b45c)+_0x343f6c[_0x3b9142(0x1df,_0x540aef._0x3a5db6)]+_0x1c8b8a(_0x540aef._0x36a2ac,_0x540aef._0x23283b)+_0x343f6c[_0x1c8b8a(_0x540aef._0x628057,'INsS')]+_0x3b9142(_0x540aef._0x241da1,'nE[j')+_0x343f6c[_0x83f31f(_0x540aef._0x45f419,_0x540aef._0x2be61b)]+_0x1c8b8a(_0x540aef._0x3150a6,_0x540aef._0x14a891)+Object[_0x1c8b8a(_0x540aef._0x3c7fd9,_0x540aef._0x209f3a)](_0x343f6c)[_0x83f31f(_0x540aef._0x22dd17,_0x540aef._0x4eccc7)](_0x1714a4=>/vis|occl|hidd|los|see/i[_0x3b9142(0x434,'I4Rh')](_0x1714a4))[_0x3b9142(_0x540aef._0xabeeaf,_0x540aef._0x55061e)](','));}catch(_0x59d6e2){}}const _0x3f97e3=_0x343f6c[_0x3b9142(_0x540aef._0x359482,_0x540aef._0x279bba)]&&(_0x343f6c[_0x83f31f(0x427,'s5sw')][_0x1c8b8a(_0x540aef._0xf13bcb,_0x540aef._0x1e6ff0)]||_0x343f6c[_0x3b9142(_0x540aef._0x19762d,_0x540aef._0x2ebbe1)][_0x3b9142(_0x540aef._0x1e2a5f,'0QMl')]||_0x343f6c[_0x83f31f(_0x540aef._0x5e2e38,_0x540aef._0x3384d8)][_0x1c8b8a(_0x540aef._0x5384e7,'eW4C')]);let _0x2eb457=_0x1a85bc(_0x3f97e3,_0x343f6c[_0x83f31f(_0x540aef._0x56a7ff,_0x540aef._0x1d1492)]&&_0x343f6c[_0x83f31f(0x2ea,'WYSz')][_0x3b9142(_0x540aef._0x12a463,_0x540aef._0x2ba8c7)]);if((!_0x2eb457||!_0x2eb457[-0x1105+-0x630+0x1735])&&_0x3f97e3&&_0x343f6c[_0x83f31f(_0x540aef._0x588694,'G5sl')]!==![]&&typeof _0x3f97e3[_0x1c8b8a(_0x540aef._0x1193ae,_0x540aef._0x14a891)]===_0x3b9142(_0x540aef._0x41e7c1,'J$qU')){const _0x390162=rootUpdateTimes[_0x83f31f(_0x540aef._0x3c0c2e,'Z[vF')](_0x3f97e3)||0x1b89+0x1efd+-0x3a86;if(_0x315bc9-_0x390162>=-0x10*0xfb+-0x1f79+0x2ff1){rootUpdateTimes[_0x83f31f(_0x540aef._0x3b8f8d,_0x540aef._0x12977f)](_0x3f97e3,_0x315bc9);try{_0x3f97e3[_0x1c8b8a(_0x540aef._0x365a09,_0x540aef._0x54cddb)]();}catch(_0x1d3f8e){}}_0x2eb457=_0x1a85bc(_0x3f97e3,_0x343f6c[_0x1c8b8a(_0x540aef._0x53c8fd,_0x540aef._0x2245d3)]&&_0x343f6c[_0x83f31f(_0x540aef._0x392a12,'Fznw')][_0x3b9142(_0x540aef._0x33217d,_0x540aef._0x5d4daf)]);}const _0x3bfdb7=_0x343f6c[_0x1c8b8a(_0x540aef._0x393572,_0x540aef._0xa831da)]?_0x343f6c[_0x1c8b8a(_0x540aef._0x51a3e7,'46ei')]['x']:_0x343f6c['x']||0x23b*-0x3+-0x1af0+0x1*0x21a1,_0x38858c=_0x343f6c[_0x1c8b8a(_0x540aef._0xad64,_0x540aef._0x18d1d7)]?_0x343f6c[_0x83f31f(0x225,_0x540aef._0x5aacef)]['y']:_0x343f6c['y']||-0x19b+-0xa9f+0xc3a,_0x1faab8=_0x343f6c[_0x3b9142(0x41f,'INsS')]?_0x343f6c[_0x1c8b8a(_0x540aef._0x2350ae,_0x540aef._0x16887d)]['z']:_0x343f6c['z']||0x314*0x6+-0x2*-0x12b3+-0x37de;if(_0x5cec28===-0x1*0x12a5+0xb*-0x332+0x35cc)_0x536d96(_0x343f6c);if(_0xe77801){let _0x34119c='';for(let _0x13d5f7=-0x1c94+0x1e95+0x39*-0x9;_0x13d5f7<-0x79*0x21+-0x3*-0x2cf+0x11*0x6d;_0x13d5f7++){const _0xbfde25=_0x2eb457?_0x2eb457[_0x13d5f7]:null,_0x2fc1ef=_0xbfde25&&_0xbfde25[_0x3b9142(_0x540aef._0x30e0ea,_0x540aef._0x30f260)]&&_0xbfde25[_0x1c8b8a(_0x540aef._0x48065b,_0x540aef._0x14a891)][_0x1c8b8a(0x2a2,_0x540aef._0x43331e)];_0x34119c+=_0x2fc1ef&&isFinite(_0x2fc1ef[0x18da+-0x254*0x1+-0x167a])&&isFinite(_0x2fc1ef[-0x1a*-0x6d+0x5c7+-0x10cc])&&isFinite(_0x2fc1ef[0x35*-0x4a+-0x945*0x1+0x9*0x2bd])?_0x3b9142(0x335,_0x540aef._0x43e884)[_0x1c8b8a(_0x540aef._0x508e35,'WYSz')](_0x2fc1ef[-0x1*0x2566+-0x1f3*-0xb+0x11*0xf1][_0x3b9142(0x30c,_0x540aef._0x3f477a)](-0x12eb+-0x17*0x9f+0x2136*0x1),',')[_0x1c8b8a(_0x540aef._0x515eea,_0x540aef._0x2080dc)](_0x2fc1ef[-0xa22*-0x1+0x24ad*0x1+-0x2ec2][_0x3b9142(_0x540aef._0x57637e,_0x540aef._0x51d32f)](0x3*-0x7a4+-0xd20+0x240e),',')[_0x1c8b8a(_0x540aef._0x5727a3,'INsS')](_0x2fc1ef[0x1b*0x61+-0x179d+-0x8*-0x1ae][_0x3b9142(_0x540aef._0x1d6b5d,_0x540aef._0x889d9)](-0x6d0+0x17b3+-0x10e1)):_0x3b9142(_0x540aef._0x37c06c,'XANU');}const _0x4cbaaa=String(_0x343f6c[_0x3b9142(0x402,_0x540aef._0x444de8)]||_0x3b2030||'');let _0x44d91a=_0xbf4a47[_0x3b9142(0x1ef,_0x540aef._0x102fbc)](_0x4cbaaa);if(_0x44d91a===undefined){const _0x28d7f8=_0x53e0f1[_0x83f31f(_0x540aef._0x14d229,_0x540aef._0x5230fc)](_0x4cbaaa);_0x44d91a='';for(let _0x2a3f6b=-0xc5b+0x1*-0x13a9+0x2004;_0x2a3f6b<_0x28d7f8[_0x3b9142(_0x540aef._0xdbe8b6,'[XJS')];_0x2a3f6b++)_0x44d91a+=_0x28d7f8[_0x2a3f6b][_0x3b9142(0x329,'s5sw')](-0xf90+-0x2444+0x171*0x24)[_0x1c8b8a(_0x540aef._0xf14560,'qpzX')](-0x1*0x102f+-0x1bdf*0x1+0x2c10,'0');if(_0xbf4a47[_0x1c8b8a(0x2af,_0x540aef._0x2080dc)]>-0x1ff2+-0x5*-0x2ba+0x12d0)_0xbf4a47[_0x3b9142(_0x540aef._0x250d55,_0x540aef._0x37ed14)]();_0xbf4a47[_0x83f31f(0x414,_0x540aef._0xabc6bc)](_0x4cbaaa,_0x44d91a);}_0x5387d8[_0x3b9142(_0x540aef._0x15282b,_0x540aef._0x40bb27)](''[_0x3b9142(_0x540aef._0x2d58cb,_0x540aef._0x19d296)](_0x3b2030,',')[_0x3b9142(_0x540aef._0x127826,'M@*8')](_0x44d91a,',')[_0x83f31f(_0x540aef._0xb38b73,_0x540aef._0x4a83c9)](_0x3bfdb7[_0x3b9142(_0x540aef._0x1576ae,_0x540aef._0x26c42e)](0x2209+0x4ef+-0x26f5),',')[_0x1c8b8a(0x346,_0x540aef._0x1d7e47)](_0x38858c[_0x3b9142(_0x540aef._0x431b93,_0x540aef._0x2fa7e0)](-0x1738+0x6*-0x5ad+0x82f*0x7),',')[_0x83f31f(_0x540aef._0x127826,_0x540aef._0x4e04d4)](_0x1faab8[_0x83f31f(_0x540aef._0x128b54,'Z[vF')](0xc1*-0x22+-0x1b35+0x1a6d*0x2),',')[_0x83f31f(_0x540aef._0x215fa4,_0x540aef._0x3ecffc)](_0x4deec8,',')[_0x3b9142(_0x540aef._0x3f4400,_0x540aef._0x174297)](_0x5cec28,',')[_0x83f31f(_0x540aef._0xb21dc5,_0x540aef._0x264a21)](Math[_0x1c8b8a(0x29c,'oOk#')](_0x343f6c['hp']||0x18b*-0x14+-0x7e4*0x2+-0x12d*-0x28))[_0x3b9142(_0x540aef._0x573520,_0x540aef._0x4b2bdf)](_0x34119c,';'));}if(_0x3da050&&_0x5cec28===0x1000+0x23fe*0x1+-0x33fd*0x1&&_0x2eb457){let _0x1d96d4=_0x1bff67,_0x375fa1=null;for(const _0x2d2ed2 of _0x4e6032){const _0x392732=_0x2eb457[_0x2d2ed2],_0x39a012=_0x392732&&_0x392732[_0x83f31f(0x37b,'[XJS')]&&_0x392732[_0x83f31f(_0x540aef._0x235c28,_0x540aef._0x26aa5e)][_0x3b9142(0x3da,_0x540aef._0x3384d8)],_0x35c0d9=_0x4f4613(_0x39a012?_0x39a012[-0x3*-0x1f2+0xbcc+-0x2*0x8cb]:_0x3bfdb7,_0x39a012?_0x39a012[0x1829+0x7f5+0x2011*-0x1]:_0x38858c,_0x39a012?_0x39a012[0x2c*-0x22+-0x1*0x1eb+0x29b*0x3]:_0x1faab8);if(!_0x35c0d9)continue;const _0x3de570=(_0x35c0d9[-0x38*-0x67+-0x157f*-0x1+0x3*-0xead]-_0x4b77ec)*(_0x35c0d9[-0x1c1*-0x15+0x178d*-0x1+-0xd48]-_0x4b77ec)+(_0x35c0d9[-0xf26*-0x2+-0x1caa+0x3*-0x8b]-_0x5bcf80)*(_0x35c0d9[-0x449*0x3+0x1aa*-0x7+0x1882]-_0x5bcf80);_0x3de570<_0x1d96d4&&(_0x1d96d4=_0x3de570,_0x375fa1=_0x35c0d9);}_0x375fa1&&(!_0x3715fa[_0x3b9142(_0x540aef._0x57b945,_0x540aef._0x5d4daf)]||_0x517b7b(_0x343f6c,_0x3bfdb7,_0x38858c,_0x1faab8))&&(_0x1bff67=_0x1d96d4,_0x3c1bca=_0x375fa1);}}let _0x5dca85=0x299+0x1*0x1270+-0x1509;if(_0x3da050&&_0x3c1bca&&_0x2e0a3c[_0x3b9142(_0x540aef._0x52f31f,_0x540aef._0x53f75a)]){if(!_0x2a0422){_0x2a0422=!![];try{_0x2536a9(_0x3b9142(_0x540aef._0x2e8a7b,_0x540aef._0x444de8)+Object[_0x1c8b8a(0x28b,_0x540aef._0x5e05c7)](_0x2e0a3c[_0x1c8b8a(0x355,_0x540aef._0x2a8bc7)])[_0x83f31f(0x349,_0x540aef._0x39f2a3)](',')+_0x3b9142(0x315,']l90')+typeof(_0x2e0a3c[_0x83f31f(_0x540aef._0xf64a3e,_0x540aef._0x996f54)]||_0x2e0a3c[_0x1c8b8a(_0x540aef._0x55ff46,_0x540aef._0xabc6bc)]&&_0x2e0a3c[_0x83f31f(_0x540aef._0x2d0a1e,'J$qU')][_0x3b9142(0x25e,_0x540aef._0x477fe1)]));}catch(_0x320520){}}const _0x1f07c4=_0x3c1bca[0x25e*0x5+0x44d*0x2+-0x1470]-_0x4b77ec,_0x388658=_0x3c1bca[0xda1+0x321+0x1*-0x10c1]-_0x5bcf80,_0x237760=_0x315bc9-(_0xc2b28b||_0x315bc9);_0xc2b28b=_0x315bc9;const _0x3bc2f4=Math[_0x3b9142(0x347,'5]m!')](-0x1f7d+-0x6*0x4d5+0x3c7c,0x3*0x8ad+-0xf79*0x1+-0xa8d-Math[_0x3b9142(_0x540aef._0x2f1bd8,_0x540aef._0x2f3f60)](-(_0x237760/(0x1a42+0x517*0x6+-0x14*0x2a5))*_0x3715fa[_0x1c8b8a(_0x540aef._0x46a515,'INsS')]*(0x7ae+0x230+0x1*-0x9d2))),_0x299c51=_0x52a6dc[_0x83f31f(0x40a,'gg^b')]>-0xb3f+0x256b+-0x1a2c?_0x52a6dc[_0x1c8b8a(_0x540aef._0x46ca62,_0x540aef._0x14a891)]:-0x27*0x23+0x2571+-0x19*0x146;if(_0x299c51>_0x4773a2)_0x4773a2=_0x299c51;const _0x8b4fd=_0x3715fa[_0x1c8b8a(_0x540aef._0x1c917e,_0x540aef._0x341221)]*(Math[_0x1c8b8a(0x3c8,_0x540aef._0x5d4daf)](_0x299c51*Math['PI']/(0xb18+0x1*-0x20c5+0x1715))/Math[_0x3b9142(_0x540aef._0x3a0241,'gg^b')](_0x4773a2*Math['PI']/(0x1d6f*0x1+0x20*0xa+-0x1d47)));try{_0x2e0a3c[_0x83f31f(_0x540aef._0x319701,_0x540aef._0x341221)][_0x3b9142(_0x540aef._0x3d9998,'I4Rh')]=(_0x2e0a3c[_0x83f31f(_0x540aef._0x450ea2,_0x540aef._0xa831da)][_0x83f31f(0x280,_0x540aef._0x90df46)]||-0x1*-0x3f5+-0x2*-0x1e9+-0x7c7)+_0x1f07c4*_0x3bc2f4*_0x8b4fd,_0x2e0a3c[_0x83f31f(0x31d,'I4Rh')][_0x1c8b8a(0x3cd,_0x540aef._0x3414a3)]=(_0x2e0a3c[_0x1c8b8a(0x355,'J$qU')][_0x83f31f(0x36f,_0x540aef._0x3ecffc)]||0x17*-0x119+-0x1b5f+0x349e)+_0x388658*_0x3bc2f4*_0x8b4fd,_0x2e0a3c[_0x83f31f(_0x540aef._0x51ce97,'nE[j')][_0x1c8b8a(_0x540aef._0xb702a6,_0x540aef._0x54cddb)]=!![],_0x5dca85=-0x24df*-0x1+-0x16f*-0x3+-0x292b;}catch(_0x327216){}}else _0x3da050&&!_0x2e0a3c[_0x83f31f(_0x540aef._0x2cd9d2,_0x540aef._0x29d468)]&&_0x2536a9(_0x83f31f(_0x540aef._0x2cd413,'Fznw'));if(_0xe77801){_0x36bf25=_0x315bc9;const _0x308411=new Array(0x8f3*-0x1+0xa9d+0x29*-0xa);for(let _0x5f4d1e=-0x2694+-0x1607*-0x1+0x108d;_0x5f4d1e<0x1*-0x2b3+-0xde9+0x10ac;_0x5f4d1e++)_0x308411[_0x5f4d1e]=_0x10bdb3[_0x5f4d1e][_0x83f31f(_0x540aef._0x2b0752,_0x540aef._0x14a891)](-0x158e+-0xa46+-0x1f*-0x107);const _0xd67398='0|'[_0x1c8b8a(_0x540aef._0x2dd437,_0x540aef._0x2ba8c7)](_0x308411[_0x1c8b8a(0x1cf,_0x540aef._0x36ceab)](','),'|')[_0x83f31f(_0x540aef._0x4f9739,_0x540aef._0x198fd3)](_0x80e29['x'][_0x83f31f(_0x540aef._0x2a371d,_0x540aef._0x142e91)](-0x3a6*-0x1+0x86*-0x3f+0x1d*0x103),',')[_0x83f31f(_0x540aef._0x2a8c32,_0x540aef._0x4b2bdf)](_0x80e29['y'][_0x83f31f(0x1f6,'gRA;
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
)](-0x2257+-0x1df7*-0x1+0x463*0x1),',')[_0x3b9142(_0x540aef._0x5727a3,_0x540aef._0x341221)](_0x80e29['z'][_0x83f31f(_0x540aef._0x319646,_0x540aef._0x2889da)](-0x59d+-0xc05*0x1+0x11a5*0x1),',')[_0x3b9142(_0x540aef._0x155ef5,'vagO')](_0x4dbf5c,',')[_0x83f31f(_0x540aef._0x6c8eef,'ECoi')](_0x5dca85,_0x1c8b8a(_0x540aef._0x305c4a,_0x540aef._0x5de87b))[_0x3b9142(_0x540aef._0x4be80d,_0x540aef._0x4eccc7)](_0x5387d8[_0x3b9142(_0x540aef._0x4860e3,_0x540aef._0x1065ec)](''));_0x5be139({'type':_0x83f31f(_0x540aef._0x4aaa85,_0x540aef._0x477fe1),'data':_0xd67398});}}catch(_0x372eec){}}_0x1b0dd6(_0x29a94e);})()));";
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      const s = document.createElement("script");
      s.textContent = PAGE_SRC;
      host.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();
