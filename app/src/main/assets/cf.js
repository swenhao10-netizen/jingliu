(function(){
var C=window.__cf||{};
var host=location.hostname;
var SITE=host.indexOf('zhihu')>=0?'zhihu':host.indexOf('bilibili')>=0?'bili':host.indexOf('douyin')>=0?'douyin':'other';
var VW=function(){return Math.min(window.innerWidth||9999,screen.width||9999);};

/* ================= 规则 ================= */
function norm(s){return (s||'').toLowerCase().replace(/[\s\u200b\u00a0·\.\-_|｜\*~～!！?？,，。、:：;；"“”'‘’()（）【】\[\]<>《》#\/\\]/g,'');}
var WORDS=[],RES=[],AUTH=[],WHITE=[];
function parse(){
  C=window.__cf||{};WORDS=[];RES=[];AUTH=[];WHITE=[];
  (C.rules||[]).forEach(function(l){
    l=(l||'').trim(); if(!l||l.charAt(0)==='!'||l.charAt(0)==='#')return;
    if(l.length>2&&l.charAt(0)==='/'&&l.lastIndexOf('/')>0){
      var k=l.lastIndexOf('/');try{RES.push({re:new RegExp(l.slice(1,k),l.slice(k+1)||'i'),src:l});}catch(e){}
    }else if(l.charAt(0)==='@'&&l.length>1){AUTH.push(norm(l.slice(1)));}
    else {var n=norm(l);if(n)WORDS.push({n:n,src:l});}
  });
  (C.white||[]).forEach(function(l){var n=norm(l);if(n&&l.charAt(0)!=='#')WHITE.push(n);});
}
parse();
function white(t){if(!WHITE.length)return false;var n=norm(t);for(var i=0;i<WHITE.length;i++)if(n.indexOf(WHITE[i])>=0)return true;return false;}
function hitText(t){
  if(!t)return null; var n=norm(t);
  for(var i=0;i<WORDS.length;i++){if(n.indexOf(WORDS[i].n)>=0)return WORDS[i].src;}
  for(var j=0;j<RES.length;j++){if(RES[j].re.test(t))return RES[j].src;}
  return null;
}
var AUTHOR_SEL='.bili-video-card__info--author,.up-name,.up-name__text,.AuthorInfo-name,.UserLink-link,.AuthorInfo .UserLink,[data-e2e="feed-video-nickname"],[class*="author"],[class*="nickname"]';
function authorText(card){var els=card.querySelectorAll(AUTHOR_SEL),t='';for(var i=0;i<els.length&&i<4;i++)t+=' '+(els[i].innerText||'');return t;}
function hitAuthor(t){if(!AUTH.length||!t)return null;var n=norm(t);for(var k=0;k<AUTH.length;k++){if(AUTH[k]&&n.indexOf(AUTH[k])>=0)return '@'+AUTH[k];}return null;}
var TITLE_SEL='.bili-video-card__info--tit,.video-name,.title,.ContentItem-title,.HotItem-title,.QuestionItem-title,.Post-Title,h2,h3';
function titleText(card){var e=card.querySelector(TITLE_SEL);return e?(e.getAttribute('title')||e.innerText||''):'';}
function durOf(card){var m=(card.innerText||'').match(/(?:^|\s)(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?:\s|$)/);if(!m)return -1;return (m[1]?+m[1]*3600:0)+(+m[2])*60+(+m[3]);}
function judge(card,isComment){
  var full=(card.innerText||'').slice(0,800);
  if(!full.trim())return undefined;
  var au=authorText(card);
  if(white(full)||white(au))return null;
  var scope=C.scope||'card';
  var t=isComment?full:(scope==='title'?(titleText(card)||full.slice(0,80)):full);
  var why=hitAuthor(au||full)||hitText(t);
  if(!why&&SITE==='bili'&&C.minDur>0&&!isComment){var d=durOf(card);if(d>=0&&d<C.minDur)why='时长<'+C.minDur+'秒';}
  return why||null;
}

/* ================= 卡片 ================= */
var CARD_SEL=[
 '.TopstoryItem','.Feed','.HotItem','.HotList-item','.List-item','.SearchResult-Card','.Card.SearchResult-Card','.QuestionAnswers-answers .List-item','.RecommendItem',
 '.bili-video-card','.feed-card','.video-card-common','.bili-dyn-item','.video-page-card-small','.video-page-operator-card-small','.bili-live-card','.floor-single-card','.search-all-list .bili-video-card',
 '[data-e2e="feed-item"]','[data-e2e="search-card"]'
].join(',');
var COMMENT_SEL='.CommentContent,.NestComment,.CommentItemV2,[data-id] > .css-jp43l4';
var stat={n:0};
function report(why,text){stat.n++;if(window.CleanFeed)try{CleanFeed.onBlocked(SITE,why,(text||'').replace(/\s+/g,' ').slice(0,60));}catch(e){}}
function hide(el){el.style.setProperty('display','none','important');el.dataset.cfHid='1';}
function scanCards(){
  document.querySelectorAll(CARD_SEL).forEach(function(card){
    if(card.dataset.cfDone)return;
    if(card.parentElement&&card.parentElement.closest('[data-cf-done]'))return; // 外层已判过
    var why=judge(card,false); if(why===undefined)return;
    card.dataset.cfDone='1';
    if(why){hide(card.closest('.feed-card')||card);report(why,card.innerText);}
  });
  if(C.scope==='all'){
    document.querySelectorAll(COMMENT_SEL).forEach(function(c){
      if(c.dataset.cfDone)return;var why=judge(c,true);if(why===undefined)return;c.dataset.cfDone='1';
      if(why){hide(c);report(why,c.innerText);}
    });
    biliComments();
  }
}
/* B站新版评论在 shadow DOM 里 */
function deepText(el,depth){if(!el||depth>6)return '';var t='';if(el.shadowRoot)t+=deepText(el.shadowRoot,depth+1);var kids=el.children||[];if(!kids.length)return t+(el.textContent||'');for(var i=0;i<kids.length;i++)t+=' '+deepText(kids[i],depth+1);return t;}
function biliComments(){
  if(SITE!=='bili')return;var root=document.querySelector('bili-comments');if(!root||!root.shadowRoot)return;
  root.shadowRoot.querySelectorAll('bili-comment-thread-renderer').forEach(function(th){
    if(th.dataset.cfDone)return;var txt=deepText(th,0);if(!txt.trim())return;th.dataset.cfDone='1';
    if(white(txt))return;var why=hitText(txt);if(why){hide(th);report(why,txt);}
  });
}

/* ================= 去“打开App/下载客户端/登录弹窗” ================= */
var BANNER_SEL=['[class*="openApp"]','[class*="OpenApp"]','[class*="open-app"]','[class*="download-app"]','[class*="DownloadApp"]','[class*="app-banner"]','[class*="AppBanner"]','[class*="launch-app"]','[class*="callApp"]','.MobileAppHeader-downloadLink','.OpenInAppButton','.download-client-trigger','.download-entry','.adcard','.ad-report','.bili-video-card__info--ad','.video-card-ad-small','.activity-m-v1','.vcd','.ad-floor-exp','.slide-ad-exp','[class*="AdblockBanner"]','.Pc-feedAd-container','.Pc-word','.Banner-adTag'].join(',');
var BANNER_TXT={'打开App':1,'打开APP':1,'下载App':1,'下载APP':1,'下载客户端':1,'打开抖音':1,'App内打开':1,'立即下载':1,'下载抖音':1,'去App观看':1,'打开知乎':1,'打开知乎App':1,'打开哔哩哔哩':1,'下载哔哩哔哩':1,'打开B站':1,'用App打开':1};
function hideBanners(){
  if(!C.noApp)return;
  try{document.querySelectorAll(BANNER_SEL).forEach(function(e){if(!e.dataset.cfB){e.dataset.cfB='1';(e.closest('.feed-card')||e.closest('.bili-video-card')||e).style.setProperty('display','none','important');}});}catch(e){}
  // B站首页的广告卡：卡片里带“广告”角标
  document.querySelectorAll('.bili-video-card__info--ad,.bili-video-card__stats--text[class*=ad]').forEach(function(e){var c=e.closest('.feed-card')||e.closest('.bili-video-card');if(c)c.style.setProperty('display','none','important');});
  document.querySelectorAll('a,button,div,span').forEach(function(e){
    if(e.children.length>0||e.dataset.cfB)return;
    var t=(e.textContent||'').trim(); if(t.length>12||!BANNER_TXT[t])return;
    e.dataset.cfB='1';
    var p=e;for(var i=0;i<3&&p.parentElement;i++){var st=getComputedStyle(p);if(st.position==='fixed'||st.position==='sticky')break;p=p.parentElement;}
    p.style.setProperty('display','none','important');
  });
}

/* ================= 手机适配（电脑版页面 → 单列） ================= */
function css(id,on,text,root){root=root||document.head||document.documentElement;var el=root.querySelector?root.querySelector('#'+id):null;if(!on){if(el)el.remove();return;}if(!el){el=document.createElement('style');el.id=id;root.appendChild(el);}if(el.textContent!==text)el.textContent=text;}
function viewport(){
  var m=document.querySelector('meta[name=viewport]');
  if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}
  var want='width=device-width,initial-scale=1,maximum-scale=5,user-scalable=yes';
  if(m.content!==want)m.content=want;
}
var BASE=
 'html,body{min-width:0!important;max-width:100vw!important;overflow-x:clip!important}'+
 'body{-webkit-text-size-adjust:100%!important}'+
 'img,video,canvas,iframe,svg{max-width:100%!important}'+
 '*{-webkit-tap-highlight-color:transparent}'+
 'pre,table{max-width:100%!important;overflow-x:auto!important;display:block}';

var ZHIHU=
 /* 顶栏 */
 '.AppHeader{min-width:0!important;width:100%!important}'+
 '.AppHeader-inner{width:100%!important;min-width:0!important;padding:0 8px!important;height:48px!important}'+
 '.AppHeader-Tabs,.AppHeader-tabs,.AppHeader-logo,.SearchBar-askButton,.AppHeader-profile .Popover:not(:last-child),.AppHeader-vipInfo,.AppHeader-creator{display:none!important}'+
 '.AppHeader-inner>*{flex-shrink:1!important;min-width:0!important}'+
 '.SearchBar,.AppHeader-SearchBar{flex:1 1 auto!important;width:auto!important;max-width:none!important;margin:0 8px 0 0!important}'+
 '.SearchBar-tool,.SearchBar-input{width:100%!important;max-width:none!important}'+
 /* 主体：去侧栏、单列 */
 '.GlobalSideBar,.Topstory-sideColumn,.Question-sideColumn,.Profile-sideColumn,.SearchSideBar,.ContentLayout-sideColumn,.Post-SideActions,.CornerButtons,.Topstory-mainColumnCard~div[class*=side],.QuestionHeader-side,.Post-Row-Content-right{display:none!important}'+
 '.App-main,.Topstory,.Topstory-container,.Question-main,.Profile-main,.Search-container,.HotList,.ContentLayout,.Post-Main,.Post-content,.Post-Row-Content,.QuestionHeader-content,.QuestionHeader-main,.QuestionPage .ListShortcut{width:100%!important;max-width:100%!important;min-width:0!important;padding-left:0!important;padding-right:0!important;margin-left:0!important;margin-right:0!important;display:block!important}'+
 '.Topstory-mainColumn,.Question-mainColumn,.Profile-mainColumn,.SearchMain,.ContentLayout-mainColumn,.Post-Row-Content-left{width:100%!important;max-width:100%!important;min-width:0!important;margin:0!important;flex:1 1 auto!important}'+
 '.QuestionHeader{min-width:0!important;padding:12px!important}.QuestionHeader-title{font-size:20px!important}'+
 '.Card,.ContentItem,.TopstoryItem,.List-item,.HotItem{border-radius:0!important;margin-left:0!important;margin-right:0!important}'+
 '.TopstoryItem,.List-item,.HotItem{padding:14px 12px!important}'+
 '.ContentItem-title{font-size:17px!important;line-height:1.5!important}'+
 '.RichText,.RichContent-inner,.Post-RichText{font-size:17px!important;line-height:1.8!important;word-break:break-word!important}'+
 '.RichText img,.RichContent img,.Post-RichText img{width:auto!important;max-width:100%!important;height:auto!important}'+
 '.RichText figure{margin:12px 0!important}'+
 '.HotItem-img{display:none!important}.HotItem{display:flex!important}'+
 /* 底部操作条：横向可滚动、按钮变大 */
 '.ContentItem-actions{flex-wrap:wrap!important;gap:6px!important;padding:8px 0!important}'+
 '.ContentItem-actions button{min-height:36px!important}'+
 '.Sticky.is-fixed,.RichContent-actions.is-fixed{left:0!important;width:100%!important}'+
 /* 评论、弹窗全屏 */
 '.Modal-wrapper{align-items:flex-end!important}'+
 '.Modal,.Modal--large,.Modal--fullPage{width:100vw!important;max-width:100vw!important;min-width:0!important;max-height:92vh!important;margin:0!important;border-radius:12px 12px 0 0!important}'+
 '.Modal-content{max-height:86vh!important;overflow-y:auto!important}'+
 '.Comments-container,.CommentListV2,.css-1jpzztt{width:100%!important;max-width:100%!important}'+
 /* 登录弹窗：仍可关闭，不强制 */
 '.signFlowModal .Modal-closeButton{display:block!important}';

var BILI=
 /* 顶栏：去大图和分区导航，只留搜索+头像 */
 '.bili-header__banner,.header-banner__inner,.bili-header__channel,.header-channel,.left-entry,.right-entry__outside.right-entry--vip,.right-entry .right-entry-item--upload,.right-entry .v-popover-wrap:not(:first-child):not(:nth-child(2)):not(:last-child),.palette-button-wrap,.fixed-sidenav-storage{display:none!important}'+
 '.bili-header,.bili-header__bar,.mini-header,.bili-header__bar.mini-header{min-width:0!important;width:100%!important;padding:0 8px!important;height:auto!important}'+
 '.bili-header__bar{position:sticky!important;top:0!important;background:#fff!important;z-index:1002!important;display:flex!important;align-items:center!important;height:52px!important;box-shadow:0 1px 0 #eee!important}'+
 '.bili-header{height:auto!important;min-height:0!important}.bili-header.fixed-header{position:sticky!important;top:0!important}'+
 '.center-search-container{position:static!important;transform:none!important;left:auto!important}'+
 '.center-search-container .center-search__bar{width:100%!important;max-width:none!important}'+
 '#nav-searchform{width:100%!important}'+
 '.right-entry>*:not(.header-avatar-wrap):not(.right-entry--message):not(.header-login-entry){display:none!important}'+
 '.center-search-container,.center-search__bar,#nav-searchform{flex:1 1 auto!important;min-width:0!important;max-width:none!important;width:auto!important;margin:6px 8px 6px 0!important}'+
 '.right-entry{flex:0 0 auto!important;margin:0!important}'+
 /* 首页：双列网格 */
 '.bili-feed4,.bili-feed4-layout,.feed2,.recommended-container_floor-aside,.container.is-version8{min-width:0!important;width:100%!important;max-width:100%!important;padding:0!important;margin:0!important}'+
 '.recommended-container_floor-aside .container,.bili-feed4 .container,.feed2 .container,.container.is-version8{display:grid!important;grid-template-columns:1fr 1fr!important;gap:10px 8px!important;padding:8px!important;width:100%!important}'+
 '.recommended-container_floor-aside .container>*{grid-column:auto!important;margin:0!important}'+
 '.recommended-swipe,.recommended-swipe-core,.bili-feed4 .header-channel,.feed-roll-btn,.flexible-roll-btn,.feed-card .bili-video-card__wrap .v-popover-wrap,.floor-single-card,.bili-live-card.is-rcmd{display:none!important}'+
 '.bili-video-card,.feed-card{width:auto!important;margin:0!important;min-width:0!important}'+
 '.bili-video-card__info{padding-top:6px!important}'+
 '.bili-video-card__info--tit{font-size:14px!important;line-height:1.35!important;-webkit-line-clamp:2!important;display:-webkit-box!important;-webkit-box-orient:vertical!important;overflow:hidden!important;max-height:2.7em!important;height:auto!important}'+
 '.bili-video-card__info--tit a{display:inline!important}'+
 '.bili-video-card__info--bottom{font-size:12px!important}'+
 '.bili-video-card__image--wrap video,.v-inline-player{display:none!important}'+
 /* 播放页：播放器在上，信息/评论/推荐依次往下 */
 '.video-container-v1,.left-container,.right-container,.video-container,#app>.video-container-v1{display:block!important;width:100%!important;max-width:100%!important;min-width:0!important;padding:0!important;margin:0!important;float:none!important;position:static!important}'+
 '.left-container,.right-container{padding:0 10px!important;box-sizing:border-box!important}'+
 '.bili-header.fixed-header,.bili-header{box-sizing:border-box!important;max-width:100vw!important}'+
 '.video-info-container h1,.video-title.special-text-indent{width:100%!important;white-space:normal!important;text-indent:0!important;overflow:visible!important;height:auto!important}'+
 '.video-info-detail-list,.video-info-detail{flex-wrap:wrap!important;width:100%!important;height:auto!important}'+
 '.video-info-detail-list .item{margin-right:10px!important}'+
 '.left-container>*,.right-container>*{max-width:100%!important;box-sizing:border-box!important}'+
 '#playerWrap,.player-wrap,#bilibili-player,#bilibili-player-placeholder,.bpx-player-container,.bpx-player-primary-area{width:100vw!important;max-width:100vw!important;height:calc(100vw*9/16)!important;min-height:0!important;margin-left:-10px!important}'+
 '.left-container{display:flex!important;flex-direction:column!important}#playerWrap,.player-wrap{order:-1!important;flex:none!important}#viewbox_report,.video-info-container{order:0!important}'+
 '.bpx-player-video-area,.bpx-player-video-wrap,.bpx-player-video-wrap video{width:100%!important;height:100%!important;max-width:100%!important}'+
 '#playerWrap{position:sticky!important;top:0!important;z-index:1001!important;background:#000!important}'+
 '.bpx-player-sending-area,.bpx-player-video-perch,.bpx-player-ctrl-wide,.bpx-player-ctrl-web,.bpx-player-ctrl-pip{display:none!important}'+
 '.bpx-player-control-wrap{opacity:1!important;visibility:visible!important}'+
 '.video-info-container,.video-toolbar-container,.up-panel-container,.video-desc-container,.video-tag-container,.base-video-sections-v1,.video-sections-v1{width:100%!important;min-width:0!important;height:auto!important;padding:8px 0!important}'+
 '.video-title,.video-info-title{font-size:17px!important;white-space:normal!important;line-height:1.4!important}'+
 '.video-info-detail{flex-wrap:wrap!important;font-size:12px!important}'+
 '.video-toolbar-left{flex-wrap:wrap!important;gap:8px!important}.video-toolbar-right{display:none!important}'+
 '.up-panel-container{display:flex!important}'+
 '.danmaku-box,.ad-report,.video-card-ad-small,.pop-live-small-mode,.slide-ad-exp,.activity-m-v1,.reco-list .ad-floor-exp,.fixed-sidenav-storage,.float-nav-exp{display:none!important}'+
 '.video-page-card-small .card-box{display:flex!important;width:100%!important}'+
 '.video-page-card-small .pic-box{width:150px!important;flex:0 0 150px!important;height:auto!important}'+
 '.video-page-card-small .info{flex:1 1 auto!important;min-width:0!important}'+
 '#commentapp,#comment,.comment-container,bili-comments{width:100%!important;max-width:100%!important;min-width:0!important}'+
 /* 登录弹窗：去扫码（同一台手机扫不了），留账号密码/短信 */
 '.bili-mini-mask .bili-mini-content-wp,.bili-mini-mask .bili-mini-content{width:96vw!important;max-width:96vw!important;min-width:0!important;padding:16px 12px!important;flex-direction:column!important}'+
 '.bili-mini-mask .login-scan-wp,.bili-mini-mask .login-scan-box,.bili-mini-mask .bili-mini-line{display:none!important}'+
 '.bili-mini-mask .login-tab-wp,.bili-mini-mask .login-pwd-wp,.bili-mini-mask .login-sms-wp,.bili-mini-mask .login-sns-wp{width:100%!important;max-width:100%!important;margin:0!important}'+
 /* passport 登录页 */
 '.login_wp,.login__main{width:100%!important;max-width:100%!important;min-width:0!important;margin:0!important;padding:0 14px!important;box-sizing:border-box!important}'+
 '.login__main{display:flex!important;flex-direction:column!important;height:auto!important}'+
 '.login__main>*{width:100%!important;max-width:100%!important;margin:0 0 16px!important;padding:0!important;position:static!important}'+
 '.login-scan,.main__left,.login-scan__qrcode,.sns_bind_left_wp,.main__mid,.main__middle-line,.login__main .line{display:none!important}'+
 '.tabs_wp,.login-pwd,.login-sms,.tab__form,.third-party-login-wrapper,.btn_wp{width:100%!important;max-width:100%!important;position:static!important;margin-left:0!important}'+
 /* 搜索页 */
 '.search-layout,.search-page-wrapper,.i_wrapper,.search-content,.search-header,.search-input,.vui_tabs{min-width:0!important;width:100%!important;max-width:100%!important;padding-left:8px!important;padding-right:8px!important}'+
 '.video-list.row,.search-all-list .video-list{display:grid!important;grid-template-columns:1fr 1fr!important;gap:8px!important;margin:0!important}'+
 '.video-list.row>div,.search-all-list .video-list>div{width:auto!important;max-width:none!important;padding:0!important;flex:none!important}'+
 /* 动态/个人空间 */
 '.bili-dyn-home--member,.bili-dyn-home--member main,.bili-dyn-list,.h-inner,.wrapper,.s-space,.space-container{width:100%!important;min-width:0!important;max-width:100%!important}'+
 'aside.left,aside.right,.bili-dyn-home--member aside{display:none!important}';

var BILI_SHADOW=':host{width:100%!important;max-width:100%!important}#contents,#feed,#header{width:100%!important;max-width:100%!important;padding:0!important}#user-avatar{transform:scale(.85)}#body{gap:8px!important}';

var DOUYIN=
 /* 左侧导航、右上角一排图标、下载入口全部去掉 */
 '#douyin-navigation,[data-e2e="douyin-navigation"],#panel-menu,#douyin-sidebar-new,#douyin-header-menuCt,[class*=download],[class*=Download],[class*=open-app],[class*=OpenApp]{display:none!important}'+
 'html,body{background:#000!important;min-width:0!important;overflow-x:clip!important}'+
 '#root,#dark{min-width:0!important;width:100vw!important}'+
 '#douyin-right-container{left:0!important;margin:0!important;padding:0!important;width:100vw!important;max-width:100vw!important;min-width:0!important;position:relative!important}'+
 /* 顶栏只留搜索框 */
 '#douyin-header{left:0!important;width:100vw!important;min-width:0!important;padding:0 8px!important;height:52px!important}'+
 '#douyin-header>div{width:100%!important;min-width:0!important;padding:0!important}'+
 '[data-e2e="searchbar-input"]{flex:1 1 auto!important;width:auto!important;min-width:0!important}'+
 '[data-e2e="searchbar-button"]{width:56px!important;min-width:0!important}'+
 /* 分类标签横向滑动 */
 '.semi-tabs-bar{overflow-x:auto!important;white-space:nowrap!important;padding:0 8px!important;scrollbar-width:none!important}'+
 '.semi-tabs-bar-arrow,.semi-tabs-bar-extra{display:none!important}'+
 '[id^=semiTabPanel]{width:100vw!important;padding:0 6px!important;box-sizing:border-box!important}'+
 /* 精选页瀑布流：改成双列网格 */
 '.jingxuan-scroll-element,.jingxuanFeedList{width:100%!important;max-width:100%!important;min-width:0!important;flex:1 1 auto!important}'+
 'div:has(> .jingxuan-scroll-element){display:block!important;width:100%!important}'+
 'div:has(> .discover-video-card-item){display:grid!important;grid-template-columns:repeat(2,minmax(0,1fr))!important;min-width:0!important;max-width:100%!important;gap:8px 6px!important;height:auto!important;width:100%!important;position:relative!important}'+
 '.discover-video-card-item{position:static!important;transform:none!important;width:auto!important;min-width:0!important;top:auto!important;left:auto!important;margin:0!important}'+
 '.discover-video-card-item *{max-width:100%!important}'+
 /* 推荐流/视频页：视频铺满，右侧按钮、底部文案浮在画面上 */
 '[data-e2e="feed-active-video"],[data-e2e="feed-video"],.playerContainer,.slider-video,.xgplayer,.xg-video-container,[data-e2e="video-player"]{width:100vw!important;max-width:100vw!important;min-width:0!important;border-radius:0!important;margin:0!important}'+
 'video{object-fit:contain!important;background:#000!important}'+
 '[data-e2e="feed-comment-icon"],[data-e2e="video-player-digg"],[data-e2e="video-player-collect"],[data-e2e="video-player-share"]{transform:scale(.9)}'+
 '.xgplayer-controls{padding:0 6px!important}.xgplayer-playswitch,.xgplayer-watch-later,.xgplayer-autoplay-setting,.xgplayer-immersive-switch-setting,.xgplayer-pip,.xgplayer-page-full-screen{display:none!important}'+
 /* 评论抽屉占满屏 */
 '[data-e2e="comment-list"],#videoSideCard,[class*=videoSideCard],[class*=comment-mainContent]{width:100vw!important;max-width:100vw!important;min-width:0!important;left:0!important;right:0!important}'+
 /* 登录弹窗：去扫码，只留验证码/密码登录 */
 '#douyin_login_comp_flat_panel{width:100vw!important;min-width:0!important;left:0!important;transform:none!important}'+
 '#douyin_login_comp_flat_panel_picture,#douyin_login_comp_scan_title,#douyin_login_comp_scan_code_login_content,#douyin_login_comp_scan_code{display:none!important}'+
 '#douyin_login_landing_flat_container{display:flex!important;flex-direction:column!important;align-items:center!important;width:100%!important;padding:0 16px!important;box-sizing:border-box!important}'+
 '#douyin_login_comp_mobile_code_login_content,#douyin_login_comp_mobile_code,#douyin_login_landing_flat_container>*{width:100%!important;max-width:340px!important;margin:0 auto!important;position:static!important;left:auto!important;transform:none!important}'+
 '#douyin_login_comp_mobile_title{display:block!important;text-align:center!important}'+
 '#douyin_login_comp_flat_panel_title{width:100%!important;text-align:center!important;left:0!important}';

/* 兜底：任何还比屏幕宽、写死了宽度的块，压回屏幕宽 */
function squeeze(){
  var vw=VW(); if(vw>700)return;
  var list=document.querySelectorAll('body > div, body > div > div, body > div > div > div, body > div > div > div > div, main, #app, #root, .App, #i_cecream, .app-v1');
  for(var i=0;i<list.length;i++){var e=list[i];if(e.dataset.cfSq)continue;var w=e.offsetWidth;if(w>vw+4){e.style.setProperty('min-width','0','important');e.style.setProperty('max-width','100vw','important');e.style.setProperty('width','100%','important');e.dataset.cfSq='1';}}
}
function fontScale(){var f=+C.font||100;return f===100?'':'html{zoom:'+(f/100)+'}';}
function zhihuDark(){if(SITE!=='zhihu')return;var r=document.documentElement;if(C.dark){if(r.getAttribute('data-theme')!=='dark')r.setAttribute('data-theme','dark');}else if(r.getAttribute('data-theme')==='dark'&&window.__cfSetDark){r.setAttribute('data-theme','light');}window.__cfSetDark=C.dark;}
function styles(){zhihuDark();
  if(C.adapt&&SITE!=='other'){
    viewport();
    var s=BASE+(SITE==='zhihu'?ZHIHU:SITE==='bili'?BILI:SITE==='douyin'?DOUYIN:'');
    if(SITE==='zhihu'&&/signin|signup|login/.test(location.pathname+location.search))s+='.SignFlowHomepage,.SignFlowHomepage-content,.SignContainer-content,.SignContainer-inner,.SignFlow,.SignFlowHomepage-content>div{width:100%!important;max-width:100%!important;min-width:0!important;margin-left:0!important;margin-right:0!important;box-sizing:border-box!important}.SignContainer-content,.SignFlowHomepage-content{display:flex!important;flex-direction:column!important}[class*=Qrcode],[class*=qrcode],.SignFlowHomepage-footer{display:none!important}';
    if(SITE==='douyin'&&location.pathname==='/')s+='.xgplayer-controls,.xgplayer-progress{display:none!important}html,body,#root,#douyin-right-container,#slidelist,[data-e2e="feed-active-video"],[data-e2e="feed-video"],.slider-video,.playerContainer{background:#000!important}'+(C.dyDm?'':'.xgplayer-danmu,xg-danmu,.danmu{display:none!important}')+'#douyin-header{display:none!important}#douyin-right-container{top:0!important;padding-top:0!important;margin-top:0!important}#slidelist,#sliderVideo,[data-e2e="slideList"]{top:0!important;margin-top:0!important}';
    if(SITE==='bili'&&/^\/([A-Za-z-]+\/)?(video|bangumi)\//.test(location.pathname))s+='#biliMainHeader,.bili-header.fixed-header{display:none!important}.video-container-v1,.left-container{padding-top:0!important;margin-top:0!important}';
    css('cf-adapt',true,s+fontScale());
    if(SITE!=='douyin')squeeze();
    if(SITE==='bili'){var bc=document.querySelector('bili-comments');if(bc&&bc.shadowRoot)css('cf-sh',true,BILI_SHADOW,bc.shadowRoot);}
  }else css('cf-adapt',false,'');
  css('cf-dark',C.dark&&(SITE==='bili'||SITE==='zhihu'),SITE==='zhihu'?'html[data-theme=dark] body,html[data-theme=dark] .Topstory,html[data-theme=dark] .App-main{background:#121212!important}':'html,body,.bili-header__bar{background:#111!important;color:#ddd!important}.bili-video-card__info--tit,.video-title{color:#eee!important}');
}

/* 悬停菜单在手机上点不开：给常见的悬停弹层加“点一下展开” */
function hoverToTap(){
  if(window.__cfHover)return;window.__cfHover=1;
  document.addEventListener('click',function(e){
    var t=e.target.closest&&e.target.closest('.v-popover-wrap,.Popover');
    if(!t)return;
    var ev=new MouseEvent('mouseenter',{bubbles:false});t.dispatchEvent(ev);
    t.dispatchEvent(new MouseEvent('mouseover',{bubbles:true}));
  },true);
}

/* B站播放器：点画面显示控制条（电脑版靠鼠标悬停） */
function biliTap(){
  if(SITE!=='bili'||window.__cfTap)return;window.__cfTap=1;
  document.addEventListener('touchstart',function(e){
    var p=e.target.closest&&e.target.closest('.bpx-player-container');if(!p)return;
    p.dispatchEvent(new MouseEvent('mousemove',{bubbles:true,clientX:e.touches[0].clientX,clientY:e.touches[0].clientY}));
  },{passive:true});
}

/* ================= 主循环 ================= */
function unlock(){ // 弹窗关掉后页面还锁着滚动：没有可见遮罩就解锁
  var b=document.body;if(!b)return;
  if(getComputedStyle(b).overflowY!=='hidden'&&getComputedStyle(document.documentElement).overflowY!=='hidden')return;
  var m=document.querySelector('.bili-mini-mask,.Modal-wrapper,#login-panel-new,[class*=login-mask],[class*=Mask]');
  if(m&&m.offsetParent!==null&&getComputedStyle(m).display!=='none')return;
  b.style.setProperty('overflow-y','auto','important');document.documentElement.style.setProperty('overflow-y','auto','important');
}
function run(){styles();hideBanners();scanCards();unlock();if(SITE==='douyin'&&!window.__cfRz){window.__cfRz=1;setTimeout(function(){window.dispatchEvent(new Event('resize'));},400);setTimeout(function(){window.dispatchEvent(new Event('resize'));},2000);}}
window.__cfRun=run;
window.__cfReload=function(){parse();document.querySelectorAll('[data-cf-done]').forEach(function(c){delete c.dataset.cfDone;if(c.dataset.cfHid){c.style.removeProperty('display');delete c.dataset.cfHid;}});run();};
run();hoverToTap();biliTap();
var timer=null;
new MutationObserver(function(){if(timer)return;timer=setTimeout(function(){timer=null;run();},300);}).observe(document.documentElement,{childList:true,subtree:true});
window.addEventListener('resize',function(){document.querySelectorAll('[data-cf-sq]').forEach(function(e){delete e.dataset.cfSq;});run();});

/* ================= 抖音：自动跳过 + 上下滑 ================= */
if(SITE==='douyin'){
  var key=function(k){var kc=k==='ArrowDown'?40:38;['keydown','keyup'].forEach(function(t){var ev=new KeyboardEvent(t,{key:k,code:k,bubbles:true,cancelable:true});try{Object.defineProperty(ev,'keyCode',{get:function(){return kc;}});Object.defineProperty(ev,'which',{get:function(){return kc;}});}catch(_){}(document.activeElement&&document.activeElement!==document.body?document.activeElement:document).dispatchEvent(ev);});};
  var inFeed=function(){return !!document.querySelector('[data-e2e="feed-active-video"]')&&!/jingxuan|search|user\//.test(location.pathname);};
  if(C.skip){
    var last='';
    setInterval(function(){
      if(!inFeed())return;var box=document.querySelector('[data-e2e="feed-active-video"]')||document;
      var desc=box.querySelector('[data-e2e="video-desc"],.video-info-detail');
      var au=box.querySelector('[data-e2e="feed-video-nickname"]');
      var text=desc?(desc.innerText||''):'';var a=au?(au.innerText||''):'';
      if(!text&&!a)return; if(white(text)||white(a))return;
      var w=hitAuthor(a)||hitText(text);
      if(w&&text+a!==last){last=text+a;if(window.CleanFeed){CleanFeed.toast('已跳过：'+w);}report(w,text);key('ArrowDown');}
    },1200);
  }
  if(C.adapt&&!window.__cfSwipe){
    window.__cfSwipe=1;var y0=0,x0=0,t0=0;
    var skipT=function(t){return t&&t.closest&&t.closest('[class*=comment],[class*=Comment],[data-cf-cm],input,textarea,[id*=login],.semi-tabs-bar,#douyin-header');};
    // 去掉控制条后，把底部作者/文案往下放
    setInterval(function(){
      if(!inFeed())return;
      var av=document.querySelector('[data-e2e="feed-active-video"]');
      if(av){
        // 去掉 AI 按钮
        [].forEach.call(document.querySelectorAll('[data-e2e="feed-active-video"] *'),function(x){
          if(x.__cfAi||x.children.length>2)return;var t=(x.innerText||'').trim();
          if(t==='AI'){
            // 只往上找到按钮本身那层（高度不超过 90），别把整列点赞收藏一起藏了
            var b=x;for(var k=0;k<4&&b.parentElement&&b.parentElement.getBoundingClientRect().height<90&&b.parentElement.children.length<=2;k++)b=b.parentElement;
            b.style.setProperty('display','none','important');x.__cfAi=1;}
        });
        // 去掉底部遮罩条（控制条去掉后露出来的那块颜色）
        var vh=window.innerHeight;
        [].forEach.call(av.querySelectorAll('div,xg-bar,xg-mask'),function(x){
          if(x.__cfM)return;var r=x.getBoundingClientRect();
          if(r.width>=window.innerWidth*0.9&&r.height>20&&r.height<260&&r.bottom>=vh-4&&r.bottom<=vh+4&&r.top>vh*0.5&&!(x.innerText||'').trim()&&!x.querySelector('video,img,canvas,xg-poster')){
            var cs=getComputedStyle(x);if(!/gradient/.test(cs.backgroundImage)&&!/blur/.test(cs.backdropFilter||''))return;
            x.style.setProperty('background-image','none','important');x.style.setProperty('backdrop-filter','none','important');x.__cfM=1;}
        });
      }
      var d=document.querySelector('[data-e2e="feed-active-video"] [data-e2e="video-desc"]');var e=d;
      while(e&&e.getAttribute&&e.getAttribute('data-e2e')!=='feed-active-video'){var cs=getComputedStyle(e);if(cs.position==='absolute'&&cs.bottom!=='auto'){if(!e.__cfB){e.__cfB=1;e.style.setProperty('bottom','14px','important');}break;}e=e.parentElement;}
    },1000);
    // 评论区：桌面版把评论放在视频右侧（被挤出屏幕），改成从下往上的半屏面板
    var cmOpen=function(){
      var list=document.querySelector('[data-e2e="comment-list"]')||[].find.call(document.querySelectorAll('div,span'),function(x){return x.children.length===0&&/^全部评论|^评论\(|^\d+条评论/.test((x.textContent||'').trim());});
      if(!list)return false;var e=list,box=null;
      var vid=document.querySelector('[data-e2e="feed-active-video"] video');
      // 评论面板 = 包含评论列表、但不包含当前视频的最大那层
      while(e&&e!==document.body){if(vid&&e.contains(vid))break;box=e;e=e.parentElement;}
      box=box||list;box.setAttribute('data-cf-cm','1');
      box.style.cssText+=';position:fixed!important;left:0!important;right:0!important;top:32vh!important;bottom:0!important;width:100vw!important;max-width:100vw!important;height:68vh!important;z-index:2147483000!important;background:#161823!important;border-radius:16px 16px 0 0!important;overflow:auto!important;transform:none!important;display:block!important;visibility:visible!important;opacity:1!important';
      // 上方视频区压暗，点一下就收起；面板顶部往下拉也收起（像手机抖音）
      var mask=document.getElementById('cf-cm-mask');
      if(!mask){mask=document.createElement('div');mask.id='cf-cm-mask';mask.setAttribute('data-cf-cm','1');mask.style.cssText='position:fixed;left:0;right:0;top:0;height:32vh;z-index:2147482999;background:rgba(0,0,0,.45)';document.body.appendChild(mask);}
      mask.style.display='block';
      var close=function(){box.style.setProperty('display','none','important');mask.style.display='none';};
      mask.onclick=function(ev){ev.stopPropagation();ev.preventDefault();close();};
      if(!box.__cfDrag){box.__cfDrag=1;var sy=0;
        box.addEventListener('touchstart',function(ev){sy=ev.touches[0].clientY;},{passive:true});
        box.addEventListener('touchend',function(ev){var dy=ev.changedTouches[0].clientY-sy;if(dy>90&&box.scrollTop<=0)close();},{passive:true});}
      return true;
    };
    // 评论：自己拉评论接口（页面自带签名），用自己的半屏面板显示并过屏蔽词；点外面或下拉收起
    var cmSheet=function(vid){
      var mask=document.getElementById('cf-cm-mask'),sh=document.getElementById('cf-cm');
      if(!mask){mask=document.createElement('div');mask.id='cf-cm-mask';mask.setAttribute('data-cf-cm','1');mask.style.cssText='position:fixed;inset:0;z-index:2147482999;background:rgba(0,0,0,.45)';document.body.appendChild(mask);
        sh=document.createElement('div');sh.id='cf-cm';sh.setAttribute('data-cf-cm','1');sh.style.cssText='position:fixed;left:0;right:0;bottom:0;height:68vh;z-index:2147483000;background:#161823;color:#eee;border-radius:16px 16px 0 0;overflow:auto;padding:14px 16px 40px;box-sizing:border-box;font-size:14px;line-height:1.6';document.body.appendChild(sh);
        var close=function(){mask.style.display='none';sh.style.display='none';};
        mask.onclick=function(ev){ev.stopPropagation();close();};
        var sy=0;sh.addEventListener('touchstart',function(ev){sy=ev.touches[0].clientY;},{passive:true});
        sh.addEventListener('touchend',function(ev){if(ev.changedTouches[0].clientY-sy>90&&sh.scrollTop<=0)close();},{passive:true});}
      mask.style.display='block';sh.style.display='block';sh.scrollTop=0;sh.innerHTML='<div style="text-align:center;color:#999;padding:20px">加载评论…</div>';
      var cursor=0,busy=false,shown=0,blocked=0;
      var load=function(){if(busy||cursor<0)return;busy=true;
        var x=new XMLHttpRequest();x.open('GET','/aweme/v1/web/comment/list/?device_platform=webapp&aid=6383&channel=channel_pc_web&aweme_id='+vid+'&cursor='+cursor+'&count=20&item_type=0');x.withCredentials=true;
        x.onload=function(){busy=false;var d;try{d=JSON.parse(x.responseText);}catch(e){d=null;}
          if(!d){sh.innerHTML='<div style="text-align:center;color:#999;padding:20px">评论加载失败（可能要先登录抖音）</div>';cursor=-1;return;}
          if(cursor===0)sh.innerHTML='<div id="cf-cm-h" style="text-align:center;color:#aaa;font-size:13px;margin-bottom:8px"></div>';
          (d.comments||[]).forEach(function(c){var t=c.text||'',u=(c.user&&c.user.nickname)||'';
            if(hitAuthor(u)||hitText(t)){blocked++;return;}shown++;
            var el=document.createElement('div');el.style.cssText='padding:10px 0;border-bottom:1px solid rgba(255,255,255,.06)';
            el.innerHTML='<div style="color:#8a8b91;font-size:12px"></div><div></div><div style="color:#8a8b91;font-size:12px"></div>';
            el.children[0].textContent=u;el.children[1].textContent=t;el.children[2].textContent=(c.digg_count?('♥ '+c.digg_count+'  '):'')+(c.reply_comment_total?(c.reply_comment_total+' 条回复'):'');sh.appendChild(el);});
          var h=document.getElementById('cf-cm-h');if(h)h.textContent=(d.total||shown)+' 条评论'+(blocked?(' · 已过滤 '+blocked):'');
          cursor=d.has_more?d.cursor:-1;};
        x.onerror=function(){busy=false;cursor=-1;sh.innerHTML='<div style="text-align:center;color:#999;padding:20px">评论加载失败</div>';};x.send();};
      sh.onscroll=function(){if(sh.scrollTop+sh.clientHeight>sh.scrollHeight-200)load();};
      load();
    };
    document.addEventListener('click',function(e){
      var c=e.target&&e.target.closest&&e.target.closest('[data-e2e="feed-comment-icon"]');if(!c)return;
      var av=c.closest('[data-e2e="feed-active-video"]')||document.querySelector('[data-e2e="feed-active-video"]');
      var vid=av&&(av.getAttribute('data-e2e-vid')||(av.querySelector('[data-e2e-vid]')||{getAttribute:function(){return null}}).getAttribute('data-e2e-vid'));
      if(!vid){var m=location.href.match(/modal_id=(\d+)/)||location.href.match(/video\/(\d+)/);vid=m&&m[1];}
      if(!vid)return;e.stopPropagation();e.preventDefault();cmSheet(vid);
    },true);
    document.addEventListener('touchstart',function(e){y0=e.touches[0].clientY;x0=e.touches[0].clientX;t0=Date.now();},{passive:true});
    // 推荐流里自己接管上下滑，禁止网页原生滚动（否则一滑同时滚动+切视频，乱跳）
    document.addEventListener('touchmove',function(e){if(inFeed()&&!skipT(e.target))e.preventDefault();},{passive:false});
    document.addEventListener('touchend',function(e){
      if(!inFeed()||skipT(e.target))return;
      var dy=e.changedTouches[0].clientY-y0,dx=e.changedTouches[0].clientX-x0;
      if(Math.abs(dy)>60&&Math.abs(dy)>Math.abs(dx)*1.5&&Date.now()-t0<700){key(dy<0?'ArrowDown':'ArrowUp');}
    },{passive:true});
  }
}
})();
