// Copy-code button and the weekly trend charts.
document.querySelectorAll("[data-copy]").forEach((button) => {
  button.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(button.dataset.copy);
      button.textContent = "Copied";
    } catch (error) {
      button.textContent = "Press and hold the code to copy";
    }
  });
});

// "load" runs after the deferred Chart.js script.
window.addEventListener("load", () => {
  const source = document.getElementById("trend");
  if (!source || !window.Chart) return; // the table still shows the numbers
  const trend = JSON.parse(source.textContent);
  // One shared scale so the small charts can be compared with each other.
  const max = Math.max(1, ...trend.series.flatMap((s) => s.counts.map((c) => c || 0)));
  Chart.defaults.font.family = "Lexend, sans-serif";
  Chart.defaults.color = "#666666";
  document.querySelectorAll("canvas[data-series]").forEach((canvas) => {
    const series = trend.series[Number(canvas.dataset.series)];
    new Chart(canvas, {
      type: "bar",
      data: {
        labels: trend.weeks,
        datasets: [{ label: series.label, data: series.counts, backgroundColor: "#257de0",
                     borderRadius: 4, maxBarThickness: 24 }],
      },
      options: {
        maintainAspectRatio: false,
        animation: false,
        interaction: { mode: "index", intersect: false },
        plugins: { legend: { display: false } },
        scales: {
          x: { grid: { display: false }, ticks: { maxRotation: 0, autoSkip: true } },
          y: { beginAtZero: true, suggestedMax: max, ticks: { precision: 0, maxTicksLimit: 4 },
               grid: { color: "#ececec" } },
        },
      },
    });
  });
});
