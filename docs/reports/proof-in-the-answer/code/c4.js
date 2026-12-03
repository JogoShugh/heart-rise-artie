// Steps through a C4 picture, for heart-deck: code on demand (deck:code). Grown from goal-in-pictures' pictures.js.
// A picture is plain SVG and HTML that reads whole with no script. Each element with data-at="n m" shows from step n
// on, and stands out at the steps it names; the root's data-steps says how many steps, data-captions what each says.
// On top of the stepping: an arrow draws itself the first time it shows, and a dot runs along each arrow that stands
// out, the call in flight. Nothing moves for a reader who asks for reduced motion.
(function () {
  "use strict";
  const me = document.currentScript && document.currentScript.src;
  const NS = "http://www.w3.org/2000/svg";
  const still = () => window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  let ids = 0;

  function one(root) {
    const n = +root.dataset.steps;
    let caps = [];
    try { caps = JSON.parse(root.dataset.captions || "[]"); } catch (e) { caps = []; }
    const items = [...root.querySelectorAll("[data-at]")].map((el) => {
      const steps = el.dataset.at.split(/\s+/).map(Number);
      return { el, steps, first: Math.min(...steps), edge: el.classList.contains("edge") };
    });
    const bar = document.createElement("div");
    bar.className = "pic-bar";
    bar.innerHTML = '<button type="button" class="pic-play" data-do="play">▶ Play</button>' +
      '<button type="button" data-do="back" aria-label="Back a step">‹</button>' +
      '<button type="button" data-do="next" aria-label="On a step">›</button>' +
      '<button type="button" data-do="all">All</button><span class="pic-where"></span><span class="pic-cap" aria-live="polite"></span>';
    root.prepend(bar);
    root.classList.add("pic-on");
    let at = 0, timer = null;
    const play = bar.querySelector(".pic-play");

    function draw(path) {
      if (still() || !path.getTotalLength || !path.animate) return;
      const len = path.getTotalLength();
      path.animate([{ strokeDasharray: len + " " + len, strokeDashoffset: len }, { strokeDasharray: len + " " + len, strokeDashoffset: 0 }],
        { duration: 650, easing: "cubic-bezier(.2,.8,.2,1)" });
    }
    function pulse(edge) {
      const path = edge.querySelector("path");
      if (!path || still()) return;
      if (!path.id) path.id = "c4-path-" + (++ids);
      const dot = document.createElementNS(NS, "circle");
      dot.setAttribute("class", "pulse");
      dot.setAttribute("r", "4.5");
      const move = document.createElementNS(NS, "animateMotion");
      move.setAttribute("dur", "1.5s");
      move.setAttribute("repeatCount", "indefinite");
      const mp = document.createElementNS(NS, "mpath");
      mp.setAttribute("href", "#" + path.id);
      move.append(mp);
      dot.append(move);
      edge.append(dot);
    }

    function show(k) {
      const was = at;
      at = Math.max(0, Math.min(n, k));
      root.dataset.step = at;
      root.querySelectorAll(".pulse").forEach((d) => d.remove());
      for (const it of items) {
        it.el.classList.toggle("pic-future", at < it.first);
        const now = it.steps.includes(at);
        it.el.classList.toggle("pic-now", now);
        if (it.edge && now) {
          if (it.first === at && at === was + 1) draw(it.el.querySelector("path"));
          pulse(it.el);
        }
      }
      bar.querySelector(".pic-where").textContent = at + " / " + n;
      bar.querySelector(".pic-cap").textContent = at ? caps[at - 1] || "" : root.dataset.intro || "";
    }
    function stop() { clearInterval(timer); timer = null; play.textContent = "▶ Play"; }
    function start() {
      if (timer) return stop();
      if (at >= n) show(0);
      play.textContent = "❚❚ Pause";
      timer = setInterval(() => { if (at >= n) stop(); else show(at + 1); }, 2600);
      show(at + 1);
    }
    bar.addEventListener("click", (e) => {
      const b = e.target.closest("button");
      if (!b) return;
      if (b.dataset.do === "play") start();
      else { stop(); show(b.dataset.do === "all" ? n : at + (b.dataset.do === "next" ? 1 : -1)); }
    });
    show(0);
    return { root, bar, stop, start, step: (d) => { stop(); show(at + d); } };
  }

  function mount(slide) {
    const pics = [...slide.querySelectorAll(".pic[data-steps]")].map(one);
    if (!pics.length) return null;
    // Keys the deck does not use: space plays, . and , step.
    const keys = (e) => {
      if (!pics[0].root.isConnected || e.target.matches("input, select, textarea, button")) return;
      if (e.key === " ") { e.preventDefault(); pics.forEach((p) => p.start()); }
      if (e.key === ".") pics.forEach((p) => p.step(1));
      if (e.key === ",") pics.forEach((p) => p.step(-1));
    };
    document.addEventListener("keydown", keys);
    return function unmount() {
      document.removeEventListener("keydown", keys);
      for (const p of pics) {
        p.stop(); p.bar.remove(); p.root.classList.remove("pic-on"); delete p.root.dataset.step;
        p.root.querySelectorAll(".pulse").forEach((d) => d.remove());
        p.root.querySelectorAll(".pic-future, .pic-now").forEach((el) => el.classList.remove("pic-future", "pic-now"));
      }
    };
  }

  window.deckCode = window.deckCode || {};
  window.deckCode[me] = mount;
})();
