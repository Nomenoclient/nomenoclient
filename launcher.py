import tkinter as tk
from tkinter import ttk, messagebox
import subprocess
import threading
import os
import sys
import json
import urllib.request
import urllib.error

# GitHub
GITHUB_USER = "Nomenoclient"
GITHUB_REPO = "nomenoclient"
GITHUB_API  = f"https://api.github.com/repos/{GITHUB_USER}/{GITHUB_REPO}/releases/latest"

# Путь к папке проекта
if getattr(sys, 'frozen', False):
    PROJECT_DIR = os.path.dirname(sys.executable)
else:
    PROJECT_DIR = os.path.dirname(os.path.abspath(__file__))

GRADLEW  = os.path.join(PROJECT_DIR, "gradlew.bat")
JAR_NAME = "nomenoclientdlc-1.0-SNAPSHOT.jar"
JAR_PATH = os.path.join(PROJECT_DIR, "mods", JAR_NAME)

LOCAL_VERSION_FILE = os.path.join(PROJECT_DIR, "version.txt")


def get_local_version():
    if os.path.exists(LOCAL_VERSION_FILE):
        with open(LOCAL_VERSION_FILE, "r") as f:
            return f.read().strip()
    return None


def save_local_version(ver):
    with open(LOCAL_VERSION_FILE, "w") as f:
        f.write(ver)


class Launcher(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("NomenoClient Launcher")
        self.geometry("520x360")
        self.resizable(False, False)
        self.configure(bg="#1a1a2e")
        self._cancelled = False
        self._build_ui()
        # Запускаем проверку обновлений сразу
        threading.Thread(target=self._check_update, daemon=True).start()

    def _build_ui(self):
        # Header
        header = tk.Frame(self, bg="#16213e", height=70)
        header.pack(fill="x")
        header.pack_propagate(False)
        tk.Label(
            header,
            text="✦  NomenoClient",
            font=("Segoe UI", 22, "bold"),
            fg="#e94560",
            bg="#16213e"
        ).pack(expand=True)

        # Version label
        self.version_var = tk.StringVar(value="Minecraft 1.21.4  •  Fabric")
        tk.Label(
            self,
            textvariable=self.version_var,
            font=("Segoe UI", 10),
            fg="#888",
            bg="#1a1a2e"
        ).pack(pady=(14, 0))

        # Status
        self.status_var = tk.StringVar(value="Проверка обновлений...")
        status_frame = tk.Frame(self, bg="#0f3460")
        status_frame.pack(fill="x", padx=30, pady=10)
        tk.Label(
            status_frame,
            textvariable=self.status_var,
            font=("Segoe UI", 9),
            fg="#aad4f5",
            bg="#0f3460",
            pady=6
        ).pack()

        # Progress bar + counter
        prog_frame = tk.Frame(self, bg="#1a1a2e")
        prog_frame.pack(fill="x", padx=30)

        self.progress = ttk.Progressbar(prog_frame, mode="determinate", length=460, maximum=100)
        style = ttk.Style(self)
        style.theme_use("clam")
        style.configure("TProgressbar", troughcolor="#16213e", background="#e94560", thickness=8)
        self.progress.pack(fill="x")

        self.counter_var = tk.StringVar(value="")
        tk.Label(
            self,
            textvariable=self.counter_var,
            font=("Segoe UI", 9),
            fg="#aad4f5",
            bg="#1a1a2e"
        ).pack(pady=(4, 0))

        # Buttons row
        btn_frame = tk.Frame(self, bg="#1a1a2e")
        btn_frame.pack(pady=16)

        self.btn = tk.Button(
            btn_frame,
            text="▶  ЗАПУСТИТЬ ИГРУ",
            font=("Segoe UI", 13, "bold"),
            fg="white",
            bg="#e94560",
            activebackground="#c73652",
            activeforeground="white",
            relief="flat",
            cursor="hand2",
            padx=20,
            pady=10,
            state="disabled",
            command=self.launch
        )
        self.btn.pack(side="left", padx=(0, 10))

        self.cancel_btn = tk.Button(
            btn_frame,
            text="Отмена",
            font=("Segoe UI", 10),
            fg="white",
            bg="#333",
            activebackground="#555",
            activeforeground="white",
            relief="flat",
            cursor="hand2",
            padx=12,
            pady=10,
            command=self._cancel,
            state="disabled"
        )
        self.cancel_btn.pack(side="left")

        # Footer
        tk.Label(
            self,
            text="by saskkeee  •  github.com/Nomenoclient/nomenoclient",
            font=("Segoe UI", 8),
            fg="#444",
            bg="#1a1a2e"
        ).pack(side="bottom", pady=6)

    # ── Обновление ──────────────────────────────────────────────

    def _check_update(self):
        try:
            self.after(0, lambda: self.status_var.set("Проверка обновлений..."))
            req = urllib.request.Request(GITHUB_API, headers={"User-Agent": "NomenoLauncher"})
            with urllib.request.urlopen(req, timeout=10) as resp:
                data = json.loads(resp.read().decode())

            tag        = data["tag_name"]          # e.g. "v1.0.0"
            local_ver  = get_local_version()

            self.after(0, lambda: self.version_var.set(f"Minecraft 1.21.4  •  Fabric  •  {tag}"))

            # Ищем JAR среди assets
            jar_asset = None
            for asset in data.get("assets", []):
                if asset["name"].endswith(".jar"):
                    jar_asset = asset
                    break

            if jar_asset is None:
                self.after(0, lambda: self.status_var.set("JAR не найден в релизе"))
                self.after(0, self._enable_launch)
                return

            if local_ver == tag and os.path.exists(JAR_PATH):
                self.after(0, lambda: self.status_var.set(f"Актуальная версия {tag}"))
                self.after(0, self._enable_launch)
                return

            # Нужно скачать
            url  = jar_asset["browser_download_url"]
            size = jar_asset.get("size", 0)
            self.after(0, lambda: self.cancel_btn.config(state="normal"))
            self._download_jar(url, size, tag)

        except urllib.error.URLError:
            self.after(0, lambda: self.status_var.set("Нет интернета — запуск без обновления"))
            self.after(0, self._enable_launch)
        except Exception as e:
            self.after(0, lambda: self.status_var.set(f"Ошибка: {e}"))
            self.after(0, self._enable_launch)

    def _download_jar(self, url, total_size, tag):
        try:
            os.makedirs(os.path.dirname(JAR_PATH), exist_ok=True)
            tmp_path = JAR_PATH + ".tmp"

            req = urllib.request.Request(url, headers={"User-Agent": "NomenoLauncher"})
            with urllib.request.urlopen(req, timeout=30) as resp:
                downloaded = 0
                chunk_size = 65536  # 64 KB
                with open(tmp_path, "wb") as f:
                    while True:
                        if self._cancelled:
                            f.close()
                            os.remove(tmp_path)
                            self.after(0, lambda: self.status_var.set("Загрузка отменена"))
                            self.after(0, self._enable_launch)
                            return
                        chunk = resp.read(chunk_size)
                        if not chunk:
                            break
                        f.write(chunk)
                        downloaded += len(chunk)
                        if total_size > 0:
                            pct = int(downloaded / total_size * 100)
                            mb_done  = downloaded / 1_048_576
                            mb_total = total_size  / 1_048_576
                            self.after(0, lambda p=pct, d=mb_done, t=mb_total: self._update_progress(p, d, t))

            # Заменяем старый файл
            if os.path.exists(JAR_PATH):
                os.remove(JAR_PATH)
            os.rename(tmp_path, JAR_PATH)
            save_local_version(tag)

            self.after(0, lambda: self.status_var.set(f"Обновлено до {tag}!"))
            self.after(0, lambda: self.counter_var.set(""))
            self.after(0, lambda: self.cancel_btn.config(state="disabled"))
            self.after(0, self._enable_launch)

        except Exception as e:
            self.after(0, lambda: self.status_var.set(f"Ошибка загрузки: {e}"))
            self.after(0, self._enable_launch)

    def _update_progress(self, pct, mb_done, mb_total):
        self.progress["value"] = pct
        self.status_var.set("Скачивание обновления...")
        self.counter_var.set(f"{mb_done:.1f} MB / {mb_total:.1f} MB  ({pct}%)")

    def _cancel(self):
        self._cancelled = True
        self.cancel_btn.config(state="disabled")

    def _enable_launch(self):
        self.progress["value"] = 100
        self.btn.config(state="normal")

    # ── Запуск игры ─────────────────────────────────────────────

    def launch(self):
        self.btn.config(state="disabled", text="Запускается...")
        self.status_var.set("Запуск Minecraft...")
        self.progress.config(mode="indeterminate")
        self.progress.start(12)
        threading.Thread(target=self._run_game, daemon=True).start()

    def _run_game(self):
        try:
            if not os.path.exists(GRADLEW):
                self.after(0, lambda: messagebox.showerror(
                    "Ошибка",
                    f"gradlew.bat не найден:\n{GRADLEW}"
                ))
                self.after(0, self._reset)
                return

            proc = subprocess.Popen(
                [GRADLEW, "runClient"],
                cwd=PROJECT_DIR,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
                encoding="utf-8",
                errors="replace",
                creationflags=subprocess.CREATE_NO_WINDOW
            )

            for line in proc.stdout:
                line = line.strip()
                if line and any(k in line for k in ["> Task", "BUILD", "ERROR", "Exception"]):
                    self.after(0, lambda l=line: self.status_var.set(l[:70]))

            proc.wait()

            if proc.returncode != 0:
                self.after(0, lambda: messagebox.showerror("Ошибка", f"Gradle завершился с кодом {proc.returncode}"))
            else:
                self.after(0, lambda: self.status_var.set("Игра запущена!"))

        except Exception as e:
            self.after(0, lambda: messagebox.showerror("Ошибка", str(e)))

        self.after(0, self._reset)

    def _reset(self):
        self.progress.stop()
        self.progress.config(mode="determinate")
        self.progress["value"] = 100
        self.btn.config(state="normal", text="▶  ЗАПУСТИТЬ ИГРУ")


if __name__ == "__main__":
    app = Launcher()
    app.mainloop()
