// New Year's gift at the top of the page. Everything it needs is in this file: loaded from index.html
// where the gift should appear, it adds itself there. Without JavaScript, or after the end date, the page
// simply has no gift. All information and the download stay on the page either way.
(() => {
  const gift = {
    end: new Date(2027, 1, 1), // first moment without the gift, in the visitor's time: 1 February 2027
    color: { card: "#6646dc", text: "#fff", box: "#d0ff60", shade: "#a9dc35", ribbon: "#1d1c2a", button: "#d0ff60", buttonText: "#1d1c2a" },
    confetti: ["#d0ff60", "#c6b7ff", "#fe783c", "#6646dc", "#ffde7f"],
    closed: { title: "Happy New Year! This is for you.", text: "Version 0.3.0 is our New Year’s gift. Open it to see what’s new.", button: "Open your gift" },
    opened: { title: "Happy New Year! Enjoy.", text: "Here is what’s new in version 0.3.0. Pick one to read more.", button: "Wrap it up again" },
    items: [
      { icon: "cup", link: "#cups", title: "Two new cups", text: "Ultra Cup and Junior Cup: eight leagues with their own trainers and rental Pokémon." },
      { icon: "assistant", link: "#easy", title: "An assistant", text: "Answer three questions and get the settings that suit you." },
      { icon: "door", link: "#red-door", title: "A red door", text: "Go from the game back to the launcher. It asks first." },
      { icon: "play", link: "#auto-play", title: "Auto-play", text: "Let the app open straight into the game, if you like." }
    ],
    download: ".hero .btn" // the page's own download button: its link and text are reused
  };
  if (new Date() >= gift.end) return;

  const icons = {
    cup: '<path d="M7 4h10v6a5 5 0 0 1-10 0zM7 6H3c0 4 2 5 4 5m10-5h4c0 4-2 5-4 5m-5 4v4m-4 1h8"/>',
    assistant: '<path d="m3 6 2 2 3-4M3 13l2 2 3-4M3 20l2 2 3-4M12 6h9m-9 7h9m-9 7h9"/>',
    door: '<path fill="#e5484d" d="M6 3h12v18H6z"/><path d="M3 21h18M14.5 12v.5"/>',
    play: '<path fill="currentColor" d="M7 4v16l13-8z"/>'
  };
  const style = document.createElement("style");
  style.textContent = `
.gift{margin-top:clamp(18px,2.4vw,32px);border-radius:24px;background:var(--gift-card);color:var(--gift-text)}
.gift button{display:flex;align-items:center;gap:clamp(18px,3vw,40px);width:100%;padding:22px clamp(20px,3.5vw,46px);border:0;border-radius:24px;background:none;color:inherit;font:inherit;text-align:left;cursor:pointer;touch-action:manipulation;-webkit-tap-highlight-color:transparent}
.gift-box{flex:none;width:104px;height:104px;overflow:visible;stroke:none}
.gift-box g{transform-box:fill-box;transform-origin:50% 100%;transition:transform .5s cubic-bezier(.3,1.7,.5,1)}
.gift:not(.open) .gift-box{animation:gift-wobble 2.2s 2 .6s}
.gift:not(.open) button:hover .gift-lid{transform:translateY(-7px) rotate(-4deg)}
.gift.open .gift-lid{transform:translate(20px,-21px) rotate(24deg)}
.gift-words{flex:1;min-width:0}
.gift-words b{display:block;font-size:clamp(24px,2.7vw,36px);line-height:1.1;letter-spacing:-.045em;font-weight:900}
.gift-words span{display:block;margin-top:8px}
.gift-pill,.gift-more a{display:inline-block;padding:13px 22px;border-radius:14px;background:var(--gift-button);color:var(--gift-button-text);font-weight:bold;text-decoration:none;text-align:center}
.gift-pill{flex:none}
.gift.open .gift-pill{background:none;color:inherit;box-shadow:inset 0 0 0 1.5px}
@media(hover:hover){.gift button:hover .gift-pill,.gift-more a:hover{text-decoration:underline;text-underline-offset:4px}}
.gift-inside{display:grid;grid-template-rows:0fr;visibility:hidden;transition:grid-template-rows .5s,visibility .5s}
.gift.open .gift-inside{grid-template-rows:1fr;visibility:visible}
.gift-inside>div{overflow:hidden;min-height:0}
.gift ul{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:14px;list-style:none;margin:0;padding:8px clamp(20px,3.5vw,46px) 0}
.gift li{margin:0;padding:0;display:grid}
.gift li:before{content:none}
.gift li a{display:block;padding:20px;border-radius:16px;background:#fff;color:#1d1c2a;text-decoration:none;font-size:16px;line-height:1.45}
.gift li a:hover b{text-decoration:underline;text-underline-offset:4px}
.gift li svg{display:block;width:34px;height:34px;margin-bottom:12px;color:#1d1c2a}
.gift li b{display:block;font-size:20px;letter-spacing:-.03em;margin-bottom:4px}
.gift.open li{animation:gift-pop .55s backwards cubic-bezier(.3,1.5,.5,1);animation-delay:calc(.15s + var(--i)*.1s)}
.gift-more{padding:20px clamp(20px,3.5vw,46px) 26px}
.gift :is(a,button):focus-visible{outline:3px solid #ffb347;outline-offset:-5px}
.gift-confetti{position:fixed;inset:0;overflow:hidden;pointer-events:none;z-index:9}
.gift-confetti i{position:absolute;width:9px;height:14px;border-radius:2px}
@keyframes gift-wobble{0%,55%,100%{transform:none}62%,78%{transform:rotate(-7deg)}70%,86%{transform:rotate(7deg)}}
@keyframes gift-pop{from{opacity:0;transform:translateY(-50px) scale(.6)}}
@media(max-width:1060px){.gift ul{grid-template-columns:1fr 1fr}}
@media(max-width:760px){
 .gift button{flex-wrap:wrap;gap:16px;padding:18px}
 .gift-box{width:76px;height:76px}.gift-words{flex-basis:0}.gift-words b{font-size:23px}.gift-words span{font-size:16px;line-height:1.4}
 .gift-pill{width:100%}
 .gift ul{grid-template-columns:1fr;gap:10px;padding:2px 18px 0}
 .gift li a{display:grid;grid-template-columns:34px 1fr;gap:0 14px;padding:14px}
 .gift li svg{margin:0;grid-row:span 2}.gift li b{font-size:18px;margin:0}
 .gift-more{padding:14px 18px 18px}.gift-more a{display:block}
}
@media(prefers-reduced-motion:reduce){.gift *{animation:none!important;transition:none!important}}
@media print{.gift{display:none}}`;

  const card = document.createElement("section");
  card.className = "gift wrap";
  card.setAttribute("aria-label", "New Year’s gift");
  const names = { card: "card", text: "text", button: "button", buttonText: "button-text" };
  for (const key in names) card.style.setProperty("--gift-" + names[key], gift.color[key]);
  const { box, shade, ribbon } = gift.color;
  card.innerHTML = `<button type="button" aria-expanded="false" aria-controls="gift-inside">
<svg class="gift-box" viewBox="0 0 104 104" aria-hidden="true"><path fill="${box}" d="M14 46h76v46a6 6 0 0 1-6 6H20a6 6 0 0 1-6-6z"/><path fill="${shade}" d="M14 46h76v9H14z"/><path fill="${ribbon}" d="M44 46h16v52H44z"/>
<g class="gift-lid"><path fill="none" stroke="${ribbon}" stroke-width="7" stroke-linejoin="round" d="M52 27C41 3 18 9 25 20c4 6 16 7 27 7 11 0 23-1 27-7C86 9 63 3 52 27z"/><rect x="7" y="27" width="90" height="21" rx="5" fill="${box}"/><path fill="${ribbon}" d="M44 27h16v21H44z"/></g></svg>
<span class="gift-words"><b></b><span></span></span><span class="gift-pill"></span></button>
<div class="gift-inside" id="gift-inside"><div><ul>${gift.items.map((item, i) => `<li style="--i:${i}"><a href="${item.link}"><svg viewBox="0 0 24 24" aria-hidden="true">${icons[item.icon]}</svg><b>${item.title}</b>${item.text}</a></li>`).join("")}</ul>
<div class="gift-more"><a></a></div></div></div>`;
  const button = card.querySelector("button");

  function show(open) {
    const words = open ? gift.opened : gift.closed;
    card.classList.toggle("open", open);
    button.setAttribute("aria-expanded", open);
    card.querySelector(".gift-words b").textContent = words.title;
    card.querySelector(".gift-words span").textContent = words.text;
    card.querySelector(".gift-pill").textContent = words.button;
  }
  function throwConfetti() {
    if (!card.animate || matchMedia("(prefers-reduced-motion:reduce)").matches) return;
    const from = card.querySelector(".gift-box").getBoundingClientRect();
    const layer = document.createElement("div");
    layer.className = "gift-confetti";
    layer.setAttribute("aria-hidden", "true");
    document.body.append(layer);
    for (let i = 0; i < 70; i++) {
      const piece = document.createElement("i");
      piece.style.cssText = `left:${from.left + from.width / 2}px;top:${from.top + from.height / 3}px;background:${gift.confetti[i % gift.confetti.length]}`;
      layer.append(piece);
      const x = (Math.random() - .3) * Math.min(innerWidth, 1100), up = 60 + Math.random() * 180, turn = Math.random() * 900;
      piece.animate([
        { transform: "none", easing: "cubic-bezier(.1,.7,.4,1)" },
        { transform: `translate(${x * .7}px,${-up}px) rotate(${turn / 2}deg)`, offset: .3, easing: "ease-in" },
        { transform: `translate(${x}px,${innerHeight * .8}px) rotate(${turn}deg)`, opacity: 0 }
      ], { duration: 1600 + Math.random() * 1000, fill: "forwards" });
    }
    setTimeout(() => layer.remove(), 2700);
  }
  button.addEventListener("click", () => {
    const open = !card.classList.contains("open");
    const page = document.querySelector(gift.download), copy = card.querySelector(".gift-more a");
    copy.href = page.href;
    copy.textContent = page.textContent.trim();
    show(open);
    if (open) throwConfetti();
  });
  show(false);
  document.head.append(style);
  document.currentScript.before(card);
})();
