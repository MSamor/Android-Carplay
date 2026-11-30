const reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
const revealCards = document.querySelectorAll(".reveal");

if (!reducedMotion.matches && "IntersectionObserver" in window) {
  document.documentElement.classList.add("motion");
  const observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (entry.isIntersecting) {
          entry.target.classList.add("visible");
          observer.unobserve(entry.target);
        }
      }
    },
    { threshold: 0.12 },
  );
  revealCards.forEach((card) => observer.observe(card));
}

const showcase = document.querySelector("#showcase");
const player = document.querySelector("#now-playing");
const views = [...showcase.querySelectorAll("button[data-view]")];
for (const button of views) {
  button.addEventListener("click", () => {
    const music = button.dataset.view === "music";
    showcase.dataset.view = button.dataset.view;
    views.forEach((view) =>
      view.setAttribute("aria-pressed", String(button === view)),
    );
    player.setAttribute("aria-hidden", String(!music));
    document.querySelector("#demo-description").textContent = music
      ? "中控已切到音乐，仪表仍显示原来的路线。"
      : "中控显示大地图，仪表显示独立的路线画面。";
    document
      .querySelector(".wave")
      .getAnimations({ subtree: true })
      .forEach((animation) => {
        if (music) animation.currentTime = 0;
      });
  });
}

const replay = document.querySelector("#replay");
const stages = [...document.querySelectorAll("#flow-stages li")];
const flowStatus = document.querySelector("#flow-status");
let flowTimer;
function setStage(index) {
  stages.forEach((stage, position) => {
    stage.classList.toggle("active", position === index);
    stage.classList.toggle("done", position < index);
    if (position === index) stage.setAttribute("aria-current", "step");
    else stage.removeAttribute("aria-current");
  });
}
replay.addEventListener("click", () => {
  clearInterval(flowTimer);
  if (reducedMotion.matches) {
    setStage(stages.length);
    flowStatus.textContent = "步骤演示完成，开始画面传输。";
    return;
  }
  let current = 0;
  setStage(current);
  flowStatus.textContent = "正在演示蓝牙连接到首帧的全过程。";
  flowTimer = setInterval(() => {
    setStage(++current);
    if (current === stages.length) {
      clearInterval(flowTimer);
      flowStatus.textContent = "步骤演示完成，开始画面传输。";
    }
  }, 510);
});

const route = [
  [100, 440],
  [242, 360],
  [347, 367],
  [438, 290],
  [450, 177],
  [552, 139],
  [643, 50],
];
const minorRoads = Array.from({ length: 23 }, (_, index) => {
  const y = index * 24 - 24;
  return [
    [-20, y],
    [182, y - 41],
    [370, y + 12],
    [579, y - 41],
    [840, y - 8],
  ];
});
const crossRoads = Array.from({ length: 17 }, (_, index) => {
  const x = index * 51 - 18;
  return [
    [x + 60, -60],
    [x + 12, 133],
    [x - 30, 289],
    [x + 4, 527],
  ];
});
const parks = [
  [37, 65, 112, 79],
  [506, 238, 155, 100],
  [639, 116, 91, 78],
  [154, 210, 89, 102],
  [310, 74, 114, 72],
  [38, 311, 94, 59],
];
const river = [
  [168, -20],
  [221, 74],
  [310, 133],
  [343, 236],
  [407, 403],
  [514, 515],
];
const maps = [...document.querySelectorAll("canvas[data-map]")];
const visible = new Set(maps);
const lifetime = 4600;
let startTime = 0;
let animationFrame = 0;

function paint(canvas, fraction) {
  const context = canvas.getContext("2d");
  if (!context) return;
  const { width, height } = canvas;
  const cluster = canvas.dataset.map === "cluster";
  context.setTransform(width / 800, 0, 0, height / 488, 0, 0);
  context.fillStyle = "#343d2d";
  context.fillRect(0, 0, 800, 488);
  context.fillStyle = "#414d35";
  parks.forEach(([x, y, w, h]) => context.fillRect(x, y, w, h));
  const stroke = (points, color, thickness) => {
    context.beginPath();
    points.forEach(([x, y], index) =>
      index ? context.lineTo(x, y) : context.moveTo(x, y),
    );
    context.strokeStyle = color;
    context.lineWidth = thickness;
    context.lineCap = "round";
    context.lineJoin = "round";
    context.stroke();
  };
  minorRoads.forEach((points) => stroke(points, "#505944", 3));
  crossRoads.forEach((points) => stroke(points, "#56604a", 3));
  stroke(river, "#294645", 30);
  stroke(
    [
      [-10, 278],
      [162, 258],
      [297, 280],
      [451, 244],
      [620, 230],
      [850, 257],
    ],
    "#757b60",
    6,
  );
  stroke(
    [
      [60, 490],
      [139, 297],
      [298, 179],
      [445, 136],
      [725, 54],
      [850, 49],
    ],
    "#6c755d",
    5,
  );
  stroke(route, "#232b20", cluster ? 23 : 16);
  stroke(route, "#dff390", cluster ? 14 : 9);
  const progress = Math.min(
    (route.length - 1) * fraction,
    route.length - 1.001,
  );
  const step = Math.floor(progress);
  const t = progress - step;
  const [x, y] = route[step].map(
    (value, index) => value + (route[step + 1][index] - value) * t,
  );
  context.fillStyle = "#f9ffe6";
  context.beginPath();
  context.arc(x, y, cluster ? 14 : 10, 0, 2 * Math.PI);
  context.fill();
  context.strokeStyle = "#28432a";
  context.lineWidth = 4;
  context.stroke();
}

function animate(now) {
  const progress = Math.min((now - startTime) / lifetime, 1);
  visible.forEach((canvas) => paint(canvas, 0.12 + 0.54 * progress));
  if (progress < 1 && !reducedMotion.matches)
    animationFrame = requestAnimationFrame(animate);
}
function startMap() {
  cancelAnimationFrame(animationFrame);
  maps.forEach((canvas) => paint(canvas, reducedMotion.matches ? 0.55 : 0.12));
  if (!reducedMotion.matches) {
    startTime = performance.now();
    animationFrame = requestAnimationFrame(animate);
  }
}
if ("IntersectionObserver" in window) {
  const observer = new IntersectionObserver((entries) =>
    entries.forEach(({ target, isIntersecting }) => {
      if (isIntersecting) {
        visible.add(target);
        paint(
          target,
          0.12 + 0.54 * Math.min((performance.now() - startTime) / lifetime, 1),
        );
      } else visible.delete(target);
    }),
  );
  maps.forEach((canvas) => observer.observe(canvas));
}
reducedMotion.addEventListener("change", startMap);
startMap();
