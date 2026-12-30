
import { useState } from "react";
import {
  loadExerciseImages,
  chooseDownloadsFolder,
  downloadExerciseImage
} from "./services/exerciseDownloadService";

export default function App() {
  const [folderUri, setFolderUri] = useState("");
  const [status, setStatus] = useState("Ready");
  const [running, setRunning] = useState(false);
  const [total, setTotal] = useState(796);
  const [completed, setCompleted] = useState(0);
  const [downloaded, setDownloaded] = useState(0);
  const [existing, setExisting] = useState(0);
  const [failed, setFailed] = useState(0);
  const [remaining, setRemaining] = useState(796);
  const [errors, setErrors] = useState([]);

  const progress = total > 0
    ? Math.round((completed / total) * 100)
    : 0;

  async function selectFolder() {
    try {
      setStatus("Choose your Downloads folder...");
      const uri = await chooseDownloadsFolder();
      setFolderUri(uri);
      setStatus("Folder selected successfully.");
    } catch (error) {
      setStatus(error.message || "Folder selection failed.");
    }
  }

  async function startDownload() {
    if (!folderUri || running) return;

    setRunning(true);
    setCompleted(0);
    setDownloaded(0);
    setExisting(0);
    setFailed(0);
    setErrors([]);
    setStatus("Loading exercise catalog...");

    let successCount = 0;
    let existingCount = 0;
    let failedCount = 0;
    let finishedCount = 0;
    let nextIndex = 0;

    try {
      const paths = await loadExerciseImages();

      setTotal(paths.length);
      setRemaining(paths.length);

      setStatus("Downloading illustrations...");

      async function worker() {
        while (true) {
          const index = nextIndex++;

          if (index >= paths.length) return;

          const path = paths[index];

          try {
            const result = await downloadExerciseImage(
              folderUri,
              path
            );

            if (result.status === "existing") {
              existingCount++;
            } else {
              successCount++;
            }
          } catch (error) {
            failedCount++;

            setErrors((previous) => [
              ...previous.slice(-9),
              `${path}: ${error.message || "Download failed"}`
            ]);
          }

          finishedCount++;

          setCompleted(finishedCount);
          setDownloaded(successCount);
          setExisting(existingCount);
          setFailed(failedCount);
          setRemaining(paths.length - finishedCount);
        }
      }

      await Promise.all([
        worker(),
        worker()
      ]);

      setStatus(
        failedCount === 0
          ? "Download completed successfully."
          : "Download finished with errors. Run again to retry missing files."
      );
    } catch (error) {
      setStatus(error.message || "Download failed.");
    } finally {
      setRunning(false);
    }
  }

  return (
    <main className="app">
      <header className="header">
        <div className="logo">ASCND</div>
        <div className="subtitle">ILLUSTRATION DOWNLOADER TESTER</div>
      </header>

      <section className="panel">
        <h1>Exercise Library</h1>
        <p>
          Download all 796 exercise illustrations directly
          to your Android device.
        </p>

        <div className="folder">
          <div className="folder-icon">📁</div>
          <div className="folder-info">
            <strong>Destination folder</strong>
            <span>
              {folderUri
                ? "Android folder selected"
                : "No folder selected"}
            </span>
          </div>
        </div>

        <button
          className="secondary"
          onClick={selectFolder}
          disabled={running}
        >
          Select Downloads Folder
        </button>

        <div className="destination">
          Target path:
          <strong>ASCND/assets/exercises/</strong>
        </div>

        <button
          className="primary"
          onClick={startDownload}
          disabled={!folderUri || running}
        >
          {running ? "Downloading..." : "Start Download"}
        </button>
      </section>

      <section className="panel">
        <div className="progress-heading">
          <h2>Download Progress</h2>
          <strong>{progress}%</strong>
        </div>

        <div className="progress-track">
          <div
            className="progress-fill"
            style={{ width: `${progress}%` }}
          />
        </div>

        <div className="progress-count">
          {completed} / {total} processed
        </div>

        <div className="stats">
          <div className="stat">
            <strong>{downloaded}</strong>
            <span>Downloaded</span>
          </div>

          <div className="stat">
            <strong>{existing}</strong>
            <span>Already saved</span>
          </div>

          <div className="stat">
            <strong>{failed}</strong>
            <span>Failed</span>
          </div>

          <div className="stat">
            <strong>{remaining}</strong>
            <span>Remaining</span>
          </div>
        </div>
      </section>

      <section className="panel status-panel">
        <h2>Status</h2>
        <p>{status}</p>

        {errors.length > 0 && (
          <div className="errors">
            <strong>Recent errors</strong>
            {errors.map((error, index) => (
              <p key={index}>{error}</p>
            ))}
          </div>
        )}
      </section>

      <section className="notice">
        <strong>Important</strong>
        <p>
          Keep this app open during downloading. If the app
          closes, open it again and restart. Existing files
          will be skipped and missing files retried.
        </p>
      </section>

      <footer>
        ASCND FITNESS · DOWNLOADER TEST BUILD
      </footer>
    </main>
  );
}
