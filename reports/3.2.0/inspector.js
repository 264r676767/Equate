"use strict";
const element = id => document.getElementById(id);
const legacy = [
  ["智能换算","直接输入","一句话开始换算","中英文名称和单位符号都可以。点示例即可试算，也能主动粘贴或从其他应用分享纯文本。"],
  [null,"合并身高","5 英尺 8 英寸 → 厘米","先合并为 68 英寸，再按每英寸 2.54 厘米得到 172.72 厘米。选择结果后可以继续计算。"],
  [null,"识别历史年份","1975 年的 1 美元","默认按购买力换算。输入中加上“年均汇率”可查询当年的平均汇率。"],
  ["首次启动","欢迎确认","首次启动","使用系统正按钮关闭欢迎框，随后进入主窗口。"],
  ["01  历史美元","选择 1975 年","历史美元","默认按美国 CPI-U 折算购买力。Annual rate 切换至该年官方平均汇率。"],
  [null,"美元换港币","历史美元 · HKD","选中 1975 后点 ➜ HKD。1 美元按 2025 年购买力折算，再使用 2026-12-11 的 ECB 报价。"],
  [null,"转为加拿大元","历史美元 · CAD","连续点击两次 USD，再点 ➜ CAD。来源年份保持为 1975。"],
  ["02  面积","平方英寸换英亩","10 IN² → ACRE","依次点 IN²、1、0、➜ ACRE。1 英亩等于 6,272,640 平方英寸。"],
  ["03  扩展单位","长度列表","选择 Nanometers","点 Length → MORE… 后，纳米位于首行，可直接点击单位名称。"],
  [null,"纳米换米","1 nm → m","纳米已成为源单位，默认值 1 对应 1e-9 米。"],
  [null,"重量列表","选择 Grains","切到 Weight 后再次点 MORE…，格令位于首行。"],
  [null,"格令换千克","1 gr → kg","格令已成为源单位，1 格令等于 0.06479891 克。"]
];
const regional = [
  ["语言与地区","语言设置","手动选择或跟随地区","欢迎页和设置都提供入口。启用按 IP 匹配时会先说明 Country.is 的用途。选择手动语言后，匹配会停止。"],
  [null,"简体中文","常用换算与行情","分类保留可点击的英文标签。点行情进入盘中报价，点日期查看每日参考价，两个入口均可切换来源。"],
  ["每日参考价","查看报价","欧洲央行与本地缓存","离线时可用每日参考价。币种按钮、换向、金额输入和收藏可独立操作。联网点击刷新可检查当天报价。"],
  [null,"按中文找单位","纳米 · Nanometers","本地名称和原始英文名称对应同一个单位，列表保留 android:id/text1。"],
  ["其他语言","繁體中文","繁體中文","智慧換算支援繁體中文單位和時間，例如「一小時三十分鐘換秒」。"],
  [null,"日本語","日本語","可直接输入「1キロメートルをメートルに変換」进行换算。"],
  [null,"한국어","한국어","支持「2킬로미터를 미터로 변환」等简短输入。"],
  [null,"Español","Español","可识别 2 kilómetros a metros，智能换算按当前语言处理小数逗号。"],
  [null,"Français","Français","支持 1,5 kilomètres en mètres，结果为 1500 米。"],
  [null,"Deutsch","Deutsch","支持 1,234 Kilometer in Meter，结果为 1234 米。"],
  [null,"Português","Português","支持 3 quilogramas para gramas，结果为 3000 克。"],
  [null,"English","English","切换后原始单位键、分类文本和 OK 仍可通过系统控件树识别。"]
];
let current = 1;
let steps;
function menu() {
steps = element("device").value === "languages" ? regional : legacy;
element("steps").replaceChildren();
buttons.length = 0;

steps.forEach(([group, label], index) => {
  if (group) {
    const h = document.createElement("h3");
    h.textContent = group;
    element("steps").append(h);
  }
  const b = document.createElement("button");
  const no = document.createElement("span");
  no.textContent = String(index + 1).padStart(2, "0");
  b.append(no, label);
  b.onclick = () => { current = index; render(); };
  buttons.push(b);
  element("steps").append(b);
});
}

const buttons = [];
menu();
function render() {
  const device = element("device").value;
  const file = Object.keys(evidence[device])[current];
  const data = evidence[device][file];
  const imagePath = "3.2.0/evidence/" + device + "/" + file;
  element("focus").hidden = true;
  buttons.forEach((b,i) => b.setAttribute("aria-current", String(i === current)));
  const active = buttons[current];
  const nav = element("steps");
  if (nav.scrollWidth > nav.clientWidth) nav.scrollLeft = active.offsetLeft - nav.offsetLeft - 12;
  element("shot").src = element("png").href = imagePath + ".png";
  element("shot").alt = steps[current][2];
  element("xml").href = imagePath + ".xml";
  element("log").href = "3.2.0/logs/" + device + ".txt";
  element("dimensions").textContent = data.width + " × " + data.height;
  element("part").textContent = device === "languages" ? "LANGUAGES & RATES" : current < 3 ? "SMART CONVERT" : current === 3 ? "START" : "FEATURE 0" + (current < 7 ? 1 : current === 7 ? 2 : 3);
  element("title").textContent = steps[current][2];
  element("description").textContent = steps[current][3];
  element("count").textContent = "核验通过 " + data.nodes.length + " 项";
  const container = element("nodes");
  container.replaceChildren();
  const mark = index => {
    const [id, kind, , clickable, [x, y, w, h]] = data.nodes[index];
    const overlay = element("focus");
    Object.assign(overlay.style, {left:x/data.width*100+"%",top:y/data.height*100+"%",
      width:w/data.width*100+"%",height:h/data.height*100+"%"});
    overlay.hidden = false;
    Array.from(container.children).forEach((b,i) => b.setAttribute("aria-pressed", String(index === i)));
    element("className").textContent = kind + (clickable ? " · clickable" : "") + "\n" + (id || "按类名与标签文字定位");
    element("className").style.whiteSpace = "pre-line";
  };
  data.nodes.forEach(([id, kind, label], i) => {
    const button = document.createElement("button");
    button.className = "node";
    const key = document.createElement("code");
    key.textContent = id.replace("com.llamacorp.equate:id/", "") || "分类标签";
    const text = document.createElement("b");
    text.textContent = label;
    button.append(key,text);
    button.title = kind + " · " + (id || label);
    button.onclick = () => mark(i);
    button.onfocus = () => mark(i);
    container.append(button);
  });
  mark(Math.max(0, data.nodes.findIndex(node => node[0].endsWith("/market_button") || node[0].endsWith("/market_result") || node[0].endsWith("/result_value") || node[0].endsWith("/smart_value"))));
}
element("device").onchange = () => { current = 1; menu(); render(); };
document.addEventListener("keydown", e => {
  if (e.target.tagName === "SELECT" || e.altKey || e.metaKey || e.ctrlKey) return;
  if (e.key !== "ArrowLeft" && e.key !== "ArrowRight") return;
  current = Math.max(0, Math.min(steps.length - 1, current + (e.key === "ArrowLeft" ? -1 : 1)));
  render();
});
render();
