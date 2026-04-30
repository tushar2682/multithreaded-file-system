import "./style.css";

type ApiEnvelope<T> = {
  success: boolean;
  message?: string;
  data?: T;
  errorCode?: string;
};

type TransferJob = {
  jobId: string;
  originalFilename: string;
  fileSizeBytes: number;
  totalChunks: number;
  chunksReceived: number;
  progressPercent: number;
  status: string;
  aiClassifiedTag?: string | null;
  anomalyDetected?: boolean | null;
  errorMessage?: string | null;
  createdAt?: string;
  updatedAt?: string;
  completedAt?: string;
};

const app = document.querySelector<HTMLDivElement>("#app");
if (!app) throw new Error("Missing #app element");

const defaultApiUrl = import.meta.env.VITE_API_BASE_URL || "http://localhost:8080";
app.innerHTML = `
  <div class="container">
    <header>
      <div class="logo">
        <svg viewBox="0 0 24 24" width="32" height="32" stroke="currentColor" stroke-width="2" fill="none" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"></path><polyline points="17 8 12 3 7 8"></polyline><line x1="12" y1="3" x2="12" y2="15"></line></svg>
        <h1>Enterprise File Transfer</h1>
      </div>
      <p class="subtitle">Secure, multithreaded, AI-augmented server-to-server transfers</p>
    </header>

    <div class="quick-start">
      <div class="card pulse-border">
        <h2>Quick Start</h2>
        <p>Don't have a file ready? Run a demo transfer with a generated test file instantly.</p>
        <button id="demoBtn" class="primary-gradient">🚀 Start One-Click Demo</button>
      </div>
    </div>

    <div class="dashboard-grid">
      <section class="card">
        <h2>Connectivity Settings</h2>
        <div class="grid">
          <label>
            Sender API Base URL
            <input id="apiBaseUrl" value="${defaultApiUrl}" placeholder="http://localhost:8080" />
          </label>
          <label>
            Auth Token / API Key
            <input id="apiKey" value="frontend-dev-key" type="password" />
          </label>
        </div>
        <div class="status-row">
          <span class="badge label">Default: frontend-dev-key</span>
        </div>
      </section>

      <section class="card">
        <h2>Initiate Transfer</h2>
        <div class="grid">
          <div class="file-upload-zone" id="dropZone">
            <input id="fileInput" type="file" />
            <p>Click to browse or drag & drop</p>
          </div>
          <button id="uploadBtn" class="primary">Initialize Upload</button>
        </div>
        <p id="uploadMsg" class="status"></p>
      </section>
    </div>

    <section class="card">
      <div class="section-header">
        <h2>Live Transfer Monitor</h2>
        <div class="badge" id="liveBadge" style="display:none">LIVE</div>
      </div>
      <div class="monitor-controls">
        <label class="job-id-field">
          Job ID
          <input id="jobIdInput" placeholder="Enter Job ID to track..." />
        </label>
        <div class="button-group">
          <button id="fetchBtn" class="secondary">Sync Now</button>
          <button id="watchBtn" class="primary">Watch Live</button>
          <button id="stopBtn" class="danger">Stop</button>
        </div>
      </div>
      <p id="watchMsg" class="status"></p>

      <div class="job-details-container">
        <div class="progress-container">
          <div class="progress-bar-bg">
            <div id="progressBar" class="progress-bar-fill" style="width: 0%"></div>
          </div>
          <span id="progressText">0%</span>
        </div>
        <pre id="jobOutput">Target a job ID to see enterprise metadata and AI insights.</pre>
      </div>
    </section>
  </div>
`;

const apiBaseUrlEl = document.getElementById("apiBaseUrl") as HTMLInputElement;
const apiKeyEl = document.getElementById("apiKey") as HTMLInputElement;
const fileInputEl = document.getElementById("fileInput") as HTMLInputElement;
const uploadBtnEl = document.getElementById("uploadBtn") as HTMLButtonElement;
const uploadMsgEl = document.getElementById("uploadMsg") as HTMLParagraphElement;
const jobIdInputEl = document.getElementById("jobIdInput") as HTMLInputElement;
const fetchBtnEl = document.getElementById("fetchBtn") as HTMLButtonElement;
const watchBtnEl = document.getElementById("watchBtn") as HTMLButtonElement;
const stopBtnEl = document.getElementById("stopBtn") as HTMLButtonElement;
const watchMsgEl = document.getElementById("watchMsg") as HTMLParagraphElement;
const jobOutputEl = document.getElementById("jobOutput") as HTMLPreElement;
const progressBarEl = document.getElementById("progressBar") as HTMLDivElement;
const progressTextEl = document.getElementById("progressText") as HTMLSpanElement;
const demoBtnEl = document.getElementById("demoBtn") as HTMLButtonElement;
const liveBadgeEl = document.getElementById("liveBadge") as HTMLSpanElement;

let timer: number | null = null;

function headers(): HeadersInit {
  const apiKey = apiKeyEl.value.trim();
  return {
    "X-API-Key": apiKey,
  };
}

async function uploadFile() {
  const file = fileInputEl.files?.[0];
  if (!file) {
    uploadMsgEl.textContent = "Choose a file first.";
    return;
  }

  uploadBtnEl.disabled = true;
  uploadMsgEl.textContent = "Uploading and starting transfer...";

  try {
    const form = new FormData();
    form.append("file", file);

    const res = await fetch(`${apiBaseUrlEl.value.trim()}/api/v1/transfer/initiate`, {
      method: "POST",
      headers: headers(),
      body: form,
    });

    const body = (await res.json()) as ApiEnvelope<TransferJob>;
    if (!res.ok || !body.success || !body.data) {
      throw new Error(body.message || `Upload failed (${res.status})`);
    }

    jobIdInputEl.value = body.data.jobId;
    uploadMsgEl.textContent = `Transfer started. Job ID: ${body.data.jobId}`;
    renderJob(body.data);
  } catch (err) {
    uploadMsgEl.textContent = `Error: ${(err as Error).message}`;
  } finally {
    uploadBtnEl.disabled = false;
  }
}

async function fetchJob() {
  const jobId = jobIdInputEl.value.trim();
  if (!jobId) {
    watchMsgEl.textContent = "Enter a job ID.";
    return;
  }

  try {
    const res = await fetch(`${apiBaseUrlEl.value.trim()}/api/v1/transfer/${jobId}`, {
      method: "GET",
      headers: {
        ...headers(),
      },
    });
    const body = (await res.json()) as ApiEnvelope<TransferJob>;
    if (!res.ok || !body.success || !body.data) {
      throw new Error(body.message || `Fetch failed (${res.status})`);
    }
    renderJob(body.data);
    watchMsgEl.textContent = `Status: ${body.data.status}`;
    if (["COMPLETED", "FAILED", "CANCELLED"].includes(body.data.status)) {
      stopWatch();
    }
  } catch (err) {
    watchMsgEl.textContent = `Error: ${(err as Error).message}`;
  }
}

function startWatch() {
  stopWatch();
  watchMsgEl.textContent = "Watching every 2s...";
  fetchJob();
  timer = window.setInterval(fetchJob, 2000);
}

function stopWatch() {
  if (timer != null) {
    window.clearInterval(timer);
    timer = null;
  }
  liveBadgeEl.style.display = "none";
}

async function startDemo() {
  demoBtnEl.disabled = true;
  uploadMsgEl.textContent = "Generating and uploading demo file...";

  try {
    // Create a 1MB dummy file
    const blob = new Blob([new Array(1024 * 1024).fill("A").join("")], { type: "text/plain" });
    const file = new File([blob], `demo-transfer-${Date.now()}.txt`, { type: "text/plain" });

    const form = new FormData();
    form.append("file", file);

    const res = await fetch(`${apiBaseUrlEl.value.trim()}/api/v1/transfer/initiate`, {
      method: "POST",
      headers: headers(),
      body: form,
    });

    const body = (await res.json()) as ApiEnvelope<TransferJob>;
    if (!res.ok || !body.success || !body.data) {
      throw new Error(body.message || `Demo failed (${res.status})`);
    }

    jobIdInputEl.value = body.data.jobId;
    uploadMsgEl.textContent = `Demo started: ${body.data.jobId}`;
    renderJob(body.data);
    startWatch();
  } catch (err) {
    uploadMsgEl.textContent = `Demo Error: ${(err as Error).message}`;
  } finally {
    demoBtnEl.disabled = false;
  }
}

function renderJob(job: TransferJob) {
  const percent = Math.round(job.progressPercent ?? 0);
  progressBarEl.style.width = `${percent}%`;
  progressTextEl.textContent = `${percent}%`;

  if (job.status === "COMPLETED") {
    progressBarEl.classList.add("completed");
  } else if (job.status === "FAILED") {
    progressBarEl.classList.add("failed");
  } else {
    progressBarEl.classList.remove("completed", "failed");
  }

  jobOutputEl.textContent = JSON.stringify(
    {
      jobId: job.jobId,
      status: job.status,
      progressPercent: percent,
      chunksReceived: job.chunksReceived,
      totalChunks: job.totalChunks,
      aiClassifiedTag: job.aiClassifiedTag,
      anomalyDetected: job.anomalyDetected,
      errorMessage: job.errorMessage,
      updatedAt: job.updatedAt,
      completedAt: job.completedAt,
    },
    null,
    2,
  );
}

uploadBtnEl.addEventListener("click", uploadFile);
fetchBtnEl.addEventListener("click", fetchJob);
watchBtnEl.addEventListener("click", () => {
  startWatch();
  liveBadgeEl.style.display = "inline-block";
});
stopBtnEl.addEventListener("click", () => {
  stopWatch();
  watchMsgEl.textContent = "Stopped.";
});
demoBtnEl.addEventListener("click", startDemo);
