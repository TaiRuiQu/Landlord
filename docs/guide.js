'use strict';
const catalog = typeof module === 'undefined' ? handbookCatalog : require('./catalog.js');
const keys = Object.keys(catalog);
const isTech = id => /^[A-FT][0-9]{2}$/.test(id);
const requirements = id => catalog[id][1].match(/[A-FT][0-9]{2}/g) || [];

function pathFor(id, ordered=new Set()) {
  if (ordered.has(id)) return ordered;
  for (const item of requirements(id)) pathFor(item, ordered);
  if (isTech(id)) ordered.add(id);
  return ordered;
}
if (typeof module !== 'undefined') module.exports = {catalog, keys, isTech, requirements, pathFor};
else startHandbook();

function startHandbook() {
const find = id => document.getElementById(id);
function node(tag, text, className='') {
  const child = document.createElement(tag);
  child.className = className;
  child.textContent = text;
  return child;
}
function button(parent, text, click, chosen) {
  const el = node('button',text);
  el.type = 'button';
  el.addEventListener('click',click);
  if (chosen!==undefined) el.setAttribute('aria-pressed',String(chosen));
  parent.append(el);
  return el;
}
function select(parent,index) {
  Array.from(parent.children).forEach((el,n) => el.setAttribute('aria-pressed',String(n===index)));
}
const tours = [
  ['接手试营','河岸的两座庄园',
    '在「松风渡 · 双人试营」按 K，选择青穗庄或赤枫庄。东岸擅长装补给，西山擅长做构件。每人一处。有人接手才开工。',
    '到国碑东边看农田。空闲时按 M，放大工坊能看见轴和工位。试营可用 /lladmin advance 1800 推进全服半小时，检查第一箱成品。',
    [['选择庄园','trial-arrival'],['青穗庄','qingsui'],['赤枫庄','chifeng'],['国情','trial-home'],['开工清单','trial-start']], ['取试营地图 ↓','RiverTrial']],
  ['从零立国','去一趟下界',
    '正式生存从松风渡出发。本人到过下界后才能合成国碑。手持国碑在主世界查看 7×7 区块，中心 5×5 立即归你，外侧一圈预留。',
    '空手潜行右键箱子和空床，存入面包。花 8 面包招募居民。国碑 4 格内打开建造页，制作水车、传动轴和研究桌。',
    [['国碑配方','handbook-monument'],['5×5 国界','frontier'],['松风渡','songfeng'],['建造目录','trial-build'],['居民','trial-people'],['设备模型','devices']], ['取生存地图 ↓','RiverValley']],
  ['开工','每五分钟一排麦',
    '设备正面朝向放置者。耕作台正面贴收割头，再往前开三排麦田。背后接箱子。研究 T01 后，侧面加播种箱，另一侧接动力。',
    '收种 3 点，面包炉 2 点，装箱台 2 点，研究桌 1 点。两台水车相隔超过 8 格，共供 8 点。检查原料、工人、出料箱和停工原因。',
    [['拼装','handbook-farm'],['工坊','trial-works'],['耕作台','trial-farm'],['面包炉','trial-oven'],['装箱台','trial-packer'],['生产报表','trial-report']]],
  ['研究','挑一个目标，补齐前置',
    '在研究桌指派一人，接通动力。每工时赚 1 点，每国每天最多 10 点。领主在线 1 小时计 1 工时，离线 3 小时计 1 工时。',
    '在试营中点选 A04 连续烘焙，选择「补齐队列 +3」。系统将只追加缺少的课题。临时矿权可以借用效果，研究前置仍靠自家技术。',
    [['研究树','trial-research'],['补齐路径','trial-path'],['研究桌','trial-lab'],['发电与用电','handbook-electric']]],
  ['做生意','一箱补给换一箱构件',
    '邀请朋友加入同一世界。两人各自到国碑西边的贸易站，背后的木桶已备好本庄货物，正面的箱子收货。',
    '由青穗庄发起默认订单，点「提出订单」「确认本批」。赤枫庄查看订单，确认本批。双方的收货箱同时收到货才算完成。缺货或箱满时整批等待。',
    [['贸易站','trial-trade'],['拟单','trial-offer'],['待交割','trial-escrow'],['盟约','trial-diplomacy']]],
  ['争矿','从集结营到青溪矿',
    '两位非盟友各到西南集结营，选中同一座矿，先报名再应战，各自确认出场。预设编队是两名僵尸和一名骷髅，每方共需 3 补给箱。',
    '公示 15 分钟。比赛时用 G 指挥，1 跟随、2 驻守、3 集结、4 撤回。中心 8 格内独占累计 600 秒获胜，20 分钟到时比控制时长。',
    [['集结营','trial-camp'],['矿场','trial-mines'],['矿道剖面','gallery'],['编队','trial-squad'],['公示','trial-waiting'],['战况','contest'],['轮盘','tactics'],['撤回','tactics-confirm'],['结算','trial-outcome']]],
  ['查地图','保留路标，定位工位',
    '按 M 打开主世界地图。左键可从图标上拖动，右键设路标，滚轮缩放。「国界」可同时开关地表的发光边线。点右上角 × 关闭。',
    '工坊选「调度 → 地图定位」，可以临时放大设备周围。金色为轴，蓝色为电缆。关图后个人路标仍会显示方向和距离。',
    [['全览','songfeng-atlas-854'],['领地','trial-estate'],['线路','trial-atlas'],['小界面','songfeng-atlas-320']]]
];
function tour(i) {
  const [,title,description,tips,pictures,world] = tours[i];
  select(find('tour'),i);
  const body = find('chapter');
  body.replaceChildren(node('h3',title),node('p',description),node('p',tips));
  if (world) {
    const link = node('a',world[0]);
    link.href = find(world[1]).href;
    link.download = '';
    body.append(link);
  }
  function shot(n) {
    const [caption,file] = pictures[n];
    select(find('frames'),n);
    find('shot').src = 'docs/preview/'+file+'.png';
    find('shot-link').href = find('shot').src;
    find('shot').alt = title+' · '+caption;
  }
  find('frames').replaceChildren();
  pictures.forEach(([name],n) => button(find('frames'),name,() => shot(n)));
  shot(0);
}
tours.forEach(([name],n) => button(find('tour'),name,() => tour(n)));
tour(0);

const places = [
  ['松风渡','40  73  -440','songfeng','从渡口沿河岸出发。避开公共广场，找一段能安放水车的流水。'],
  ['青溪矿','552  67  -440','qingxi','C02 改良水轮。两格落差的流水能让水车供 5 点动力。'],
  ['驿道矿','-216  67  8','yidao','E02 定期交货。双方都符合条件时，每 24 小时可自动交一批货。'],
  ['山城矿','-216  122  -888','shancheng','D02 招募告示。新居民的招募间隔从 6 小时缩短至 4 小时。'],
  ['松岭矿','728  69  -104','songling','B02 锯材加工。伐木台额外用 1 点动力，将原木加工成木板。沿石阶下到矿坑可查看木支架和铁轨。'],
  ['赤铜矿','-328  80  -632','chitong','A02 宽幅耕作。可启用 5×3 耕地，每排最多 5 株。矿道与吊架受保护，开采期货箱到中心界桩领取。'],
  ['青穗庄','184  66  -376','qingsui','仅限试营。东岸供应面包和补给箱。贸易站位于 175 66 -376。'],
  ['赤枫庄','-88  91  -472','chifeng','仅限试营。西山主产构件箱。贸易站位于 -97 91 -472。']
];
function place(i) {
  const [name,xyz,pic,note] = places[i];
  select(find('places'),i);
  const img = document.createElement('img');
  img.src = 'docs/preview/'+pic+'.png';
  img.alt = name+'建筑示意';
  find('place').replaceChildren(node('h3',name),node('p','X  Y  Z　/　'+xyz,'number'),node('p',note),img);
}
places.forEach(([name],i) => button(find('places'), name, () => place(i)));
place(0);

const sections = [['科技 36',isTech],['设备 20',id => id[0]==='K'],['部队 5',id => id[0]==='U']];
let section = 0;
let selected = 'T07';
function switchTo(id) {
  section = sections.findIndex(([,fits]) => fits(id));
  selected = id;
  find('search').value = '';
  drawCatalog();
}
function displayEntry(id) {
  const info = find('entry');
  const [name,need,...details] = catalog[id];
  const path = [...pathFor(id)];
  const sum = path.reduce((total,key) => total+Number(catalog[key][2]),0);
  info.replaceChildren(node('p',id,'eyebrow'),node('h3',name),node('p',details.at(-1)));
  if (isTech(id)) {
    info.append(node('p','前置　'+need+'　·　本项 '+details[0]+' 点'));
  } else if (id[0]==='K') {
    const materials = id==='K01' ? '玻璃、钻石、玻璃 / 金锭、磁石、金锭 / 铁块、烈焰粉、铁块' : details[0];
    info.append(node('p','用料　'+materials),node('p','解锁 '+need+'　·　工位 '+details[1]+'　·　动力 '+details[2]));
  } else {
    info.append(node('p','解锁 '+need+'　·　编制 '+details[0]+'　·　生命 '+details[3]),
      node('p','训练 '+details[2]+' 分钟　·　'+details[1]));
  }
  function related(title,ids) {
    if (!ids.length) return;
    const list = node('div','','tabs');
    info.append(node('h4',title),list);
    for (const other of ids) {
      const el = button(list,other,() => switchTo(other),id===other);
      el.title = other+' '+catalog[other][0];
      el.setAttribute('aria-label',el.title);
    }
  }
  related('从零研究共 '+sum+' 点',path);
  if (path.length) info.append(node('p','按每日 10 点上限，最快需 '+Math.ceil(sum/10)+' 个研究日。','note'));
  related('直接后续',keys.filter(key => requirements(key).includes(id)));
}
function drawCatalog() {
  const list = find('options');
  const needle = find('search').value.trim().toLowerCase();
  const matches = keys.filter(id => sections[section][1](id) &&
    [id,...catalog[id]].some(value => value.toLowerCase().includes(needle)));
  select(find('sections'),section);
  list.replaceChildren();
  if (!matches.length) {
    list.append(node('p','本类没有匹配项，请换个词或切换分类。'));
    find('entry').replaceChildren();
    return;
  }
  if (!matches.includes(selected)) selected=matches[0];
  const itemButtons = [];
  function highlight(id) {
    selected=id;
    const path=pathFor(id);
    itemButtons.forEach((it,n) => {
      it.classList.toggle('prior', matches[n]!==id && path.has(matches[n]));
      it.setAttribute('aria-pressed', String(matches[n]===id));
    });
    displayEntry(id);
  }
  for (const id of matches) {
    const option=button(list,catalog[id][0],() => highlight(id));
    option.prepend(node('span',id));
    itemButtons.push(option);
  }
  highlight(selected);
}
sections.forEach(([name],n) => button(find('sections'),name,() => {
  section=n;
  find('search').value='';
  drawCatalog();
}));
find('search').addEventListener('input',drawCatalog);
drawCatalog();

const audio = find('audio');
const clips = [
  ['木扣一','tap1'],['木扣二','tap2'],['翻页','leaf'],['展开舆图','atlas'],
  ['路标落定','pin'],['落印确认','seal'],['操作受阻','blocked'],['商单交割','trade'],
  ['研究完成','study'],['集结鼓响','muster'],['领地鸣钟','banner'],['整段试听','foley']
];
let playing = 11;
clips.forEach(([label,clip],i) => button(find('samples'),label,() => {
  if (!audio.paused && playing===i) { audio.pause(); return; }
  playing=i;
  audio.src='docs/preview/'+(clip==='foley'?'foley.mp3':'sounds/'+clip+'.ogg');
  find('now').textContent=label+(clip==='foley'?'　·　MP3':'　·　OGG');
  audio.play().catch(error => {
    if (i===playing && error.name!=='AbortError') find('now').textContent='浏览器无法解码，请尝试整段试听。';
  });
},false));
audio.addEventListener('play',() => select(find('samples'),playing));
audio.addEventListener('pause',() => select(find('samples'),-1));
audio.addEventListener('ended',() => select(find('samples'),-1));
}
