const sections = {
  home: ["Today · Demo dashboard", "Welcome back"],
  voice: ["Voice assistant · Demo", "Your voice, understood"],
  plan: ["Care plan · Fictional", "Today's care plan"],
  recovery: ["Recovery tracking · Fictional", "Your progress"],
  support: ["Care network · Fictional", "Support and safety"]
};

function showSection(section) {
  document.querySelectorAll(".view").forEach(view => view.classList.toggle("active", view.id === section));
  document.querySelectorAll(".nav-item").forEach(item => item.classList.toggle("active", item.dataset.section === section));
  const labels = sections[section];
  if (labels) {
    document.getElementById("section-kicker").textContent = labels[0];
    document.getElementById("page-title").textContent = labels[1];
  }
  window.scrollTo({ top: 0, behavior: "smooth" });
}

document.querySelectorAll(".nav-item").forEach(item => {
  item.addEventListener("click", () => showSection(item.dataset.section));
});
document.querySelectorAll("[data-go]").forEach(item => {
  item.addEventListener("click", () => showSection(item.dataset.go));
});

const answers = {
  "How should I clean the dressing?": "For this fictional demo, follow the exact dressing-change steps in the clinician-approved plan. Gentle cleaning and dry surroundings are examples only—not a replacement for your own plan or wound-care professional.",
  "When can I take my next dose?": "Never infer a dose or schedule from this demo. In the Android app, medication timings are available only when a fictional or real clinician has provided a verified instruction.",
  "What warning signs need urgent help?": "Heavy bleeding, rapidly spreading redness, fever, severe pain or pus can require urgent care. Seek local emergency or clinical help if concerning symptoms appear. This demo cannot assess your wound."
};

function answerQuestion(question) {
  document.getElementById("voice-status").textContent = "Demo response generated";
  document.getElementById("assistant-response").textContent = answers[question];
  document.getElementById("voice-orb").classList.remove("listening");
  document.getElementById("listen-button").textContent = "Start listening demo";
}

document.querySelectorAll("[data-question]").forEach(button => {
  button.addEventListener("click", () => answerQuestion(button.dataset.question));
});

document.getElementById("listen-button").addEventListener("click", event => {
  const orb = document.getElementById("voice-orb");
  const status = document.getElementById("voice-status");
  if (orb.classList.toggle("listening")) {
    event.target.textContent = "Listening…";
    status.textContent = "Demo is listening for a sample voice prompt";
    window.setTimeout(() => answerQuestion("How should I clean the dressing?"), 1300);
  } else {
    event.target.textContent = "Start listening demo";
  }
});

document.getElementById("language").addEventListener("change", event => {
  const toast = document.getElementById("toast");
  toast.textContent = `Demo language selected: ${event.target.value}`;
  toast.classList.add("show");
  window.setTimeout(() => toast.classList.remove("show"), 2200);
});

document.getElementById("support-demo").addEventListener("click", () => {
  document.getElementById("support-feedback").textContent =
    "Fictional demo: a consent link could give a clinician only the scopes you approve.";
});
