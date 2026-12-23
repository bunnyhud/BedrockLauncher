import os
import json
import shutil
import subprocess
import tkinter as tk
from tkinter import filedialog, messagebox
from pathlib import Path
import webbrowser
import threading
import time
import urllib.request
import zipfile

APP = "NEXORA BEDROCK PC"
BG, PANEL, PANEL2, BLUE = "#0D1B2B", "#14263A", "#1A3048", "#4DA6FF"
WHITE, MUTED, GREEN = "#FFFFFF", "#A9B8C8", "#55D69E"
DATA = Path(os.environ.get("APPDATA", str(Path.home()))) / "NEXORA BEDROCK PC"
APK_DIR = DATA / "library"
CONFIG = DATA / "settings.json"
ANDROID_PACKAGE = "com.mojang.minecraftpe"
AVD_NAME = "NEXORA_BEDROCK"
SYSTEM_IMAGE = "system-images;android-35;google_apis_playstore;x86_64"
SDK_PACKAGES = ["platform-tools", "emulator", SYSTEM_IMAGE]
SDK_URL = "https://developer.android.com/studio"

def find_sdk_root():
    candidates = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"),
                  str(Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk"),
                  r"C:\Android\Sdk"]
    for value in candidates:
        if value and Path(value).is_dir():
            return Path(value)
    return DATA / "android-sdk"

def find_sdk_tool(sdk_root, tool):
    if not sdk_root:
        return None
    candidates = [sdk_root / "cmdline-tools" / "latest" / "bin" / (tool + ".bat"),
                  sdk_root / "cmdline-tools" / "bin" / (tool + ".bat"),
                  sdk_root / "tools" / "bin" / (tool + ".bat")]
    return next((p for p in candidates if p.is_file()), None)

def find_adb():
    candidates = [
        Path(os.environ.get("ANDROID_HOME", "")) / "platform-tools" / "adb.exe",
        Path(os.environ.get("ANDROID_SDK_ROOT", "")) / "platform-tools" / "adb.exe",
        (find_sdk_root() or Path("__missing_sdk__")) / "platform-tools" / "adb.exe",
        Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk" / "platform-tools" / "adb.exe",
        Path(os.environ.get("USERPROFILE", "")) / "AppData" / "Local" / "Android" / "Sdk" / "platform-tools" / "adb.exe",
        Path(r"C:\Program Files\BlueStacks_nxt\HD-Adb.exe"),
        Path(r"C:\Program Files\BlueStacks\HD-Adb.exe"),
        Path(r"C:\LDPlayer\LDPlayer9\adb.exe"),
        Path(r"C:\LDPlayer\LDPlayer4.0\adb.exe"),
        Path(r"C:\Program Files\Nox\bin\nox_adb.exe"),
        Path(r"C:\Program Files\Microvirt\MEmu\adb.exe"),
        Path(r"C:\Program Files\Genymobile\Genymotion\tools\adb.exe"),
    ]
    from shutil import which
    found = which("adb") or which("HD-Adb")
    if found:
        return Path(found)
    return next((p for p in candidates if str(p) and p.is_file()), None)

class Nexora:
    def __init__(self, root):
        self.root = root
        self.root.title(APP)
        self.root.geometry("1020x700")
        self.root.minsize(900, 620)
        self.root.configure(bg=BG)
        DATA.mkdir(parents=True, exist_ok=True)
        APK_DIR.mkdir(parents=True, exist_ok=True)
        self.settings = self.load_settings()
        self.sdk_root = find_sdk_root()
        self.sdk_root.mkdir(parents=True, exist_ok=True)
        self.java_home = None
        self.sdkmanager = find_sdk_tool(self.sdk_root, "sdkmanager")
        self.avdmanager = find_sdk_tool(self.sdk_root, "avdmanager")
        self.emulator = (self.sdk_root / "emulator" / "emulator.exe") if self.sdk_root else None
        self.runtime_busy = False
        self.adb = Path(self.settings.get("adb_path", "")) if self.settings.get("adb_path") else find_adb()
        self.apk_path = Path(self.settings["apk_path"]) if self.settings.get("apk_path") else None
        self.build()
        self.refresh()

    def load_settings(self):
        try:
            return json.loads(CONFIG.read_text(encoding="utf-8"))
        except Exception:
            return {}

    def save_settings(self):
        self.settings["apk_path"] = str(self.apk_path) if self.apk_path and self.apk_path.exists() else ""
        self.settings["adb_path"] = str(self.adb) if self.adb and self.adb.exists() else ""
        CONFIG.write_text(json.dumps(self.settings, ensure_ascii=False, indent=2), encoding="utf-8")

    def build(self):
        head = tk.Frame(self.root, bg=BG)
        head.pack(fill="x", padx=30, pady=(22, 12))
        tk.Label(head, text="NEXORA", fg=WHITE, bg=BG, font=("Segoe UI", 28, "bold")).pack(side="left")
        tk.Label(head, text="BEDROCK • PC EDITION", fg=BLUE, bg=BG, font=("Segoe UI", 10, "bold")).pack(side="left", padx=16, pady=(14, 0))
        tk.Label(head, text="0.3.0", fg=MUTED, bg=BG, font=("Segoe UI", 10)).pack(side="right", pady=16)

        hero = tk.Frame(self.root, bg=PANEL, highlightthickness=1, highlightbackground="#29435D")
        hero.pack(fill="x", padx=30, pady=10)
        tk.Label(hero, text="ТВОЯ BEDROCK. ТВОЙ ЗАПУСК.", fg=WHITE, bg=PANEL, font=("Segoe UI", 23, "bold")).pack(anchor="w", padx=26, pady=(22, 4))
        tk.Label(hero, text="Импортируй APK один раз — NEXORA сохранит его и запомнит настройки.", fg=MUTED, bg=PANEL, font=("Segoe UI", 10)).pack(anchor="w", padx=26)
        self.status = tk.Label(hero, text="Проверяем окружение...", fg=BLUE, bg=PANEL, font=("Segoe UI", 11, "bold"))
        self.status.pack(anchor="w", padx=26, pady=(18, 3))
        self.apk_label = tk.Label(hero, text="APK: не выбран", fg=MUTED, bg=PANEL, font=("Segoe UI", 9))
        self.apk_label.pack(anchor="w", padx=26, pady=(0, 18))
        row = tk.Frame(hero, bg=PANEL)
        row.pack(fill="x", padx=26, pady=(0, 24))
        tk.Button(row, text="▶  УСТАНОВИТЬ И ИГРАТЬ", command=self.install_and_play, bg=BLUE, fg="#071321", activebackground="#78BBFF", relief="flat", font=("Segoe UI", 11, "bold"), padx=22, pady=13).pack(side="left")
        tk.Button(row, text="＋  ВЫБРАТЬ APK", command=self.import_apk, bg=PANEL2, fg=WHITE, activebackground="#29435D", relief="flat", font=("Segoe UI", 10, "bold"), padx=18, pady=13).pack(side="left", padx=10)
        tk.Button(row, text="↻  ПРОВЕРИТЬ", command=self.refresh, bg=PANEL2, fg=WHITE, activebackground="#29435D", relief="flat", font=("Segoe UI", 10, "bold"), padx=18, pady=13).pack(side="left")

        grid = tk.Frame(self.root, bg=BG)
        grid.pack(fill="both", expand=True, padx=30, pady=10)
        self.card(grid, "🤖  ANDROID-СРЕДА NEXORA", "NEXORA может подготовить Android Emulator через Android SDK и запускать его сама.", "ПОДГОТОВИТЬ СРЕДУ", self.prepare_runtime).pack(side="left", fill="both", expand=True, padx=(0, 8))
        self.card(grid, "📁  БИБЛИОТЕКА APK", "Импортированные APK хранятся в папке NEXORA на этом ПК.", "ОТКРЫТЬ БИБЛИОТЕКУ", self.open_library).pack(side="left", fill="both", expand=True, padx=8)
        self.card(grid, "🌐  MINECRAFT", "Официальная информация об игре и вариантах установки.", "ОТКРЫТЬ САЙТ", lambda: webbrowser.open("https://www.minecraft.net/")).pack(side="left", fill="both", expand=True, padx=(8, 0))
        self.log = tk.Text(self.root, height=6, bg="#091522", fg=MUTED, insertbackground=WHITE, relief="flat", font=("Consolas", 9), padx=12, pady=10)
        self.log.pack(fill="x", padx=30, pady=(6, 12))
        self.log.insert("end", "NEXORA готова. Настройки сохраняются автоматически.\n")
        self.log.configure(state="disabled")
        tk.Label(self.root, text="Первичная Android-среда загружается отдельно (несколько ГБ); нужна аппаратная виртуализация. NEXORA управляет запуском. Minecraft и лицензия в комплект не входят.", fg=MUTED, bg=BG, font=("Segoe UI", 8), wraplength=950).pack(pady=(0, 14))
        self.update_apk_label()

    def card(self, parent, title, desc, button, command):
        box = tk.Frame(parent, bg=PANEL, highlightthickness=1, highlightbackground="#29435D", padx=18, pady=18)
        tk.Label(box, text=title, fg=WHITE, bg=PANEL, font=("Segoe UI", 12, "bold")).pack(anchor="w")
        tk.Label(box, text=desc, fg=MUTED, bg=PANEL, font=("Segoe UI", 9), wraplength=220, justify="left").pack(anchor="w", pady=(12, 20))
        tk.Button(box, text=button, command=command, bg=PANEL2, fg=BLUE, activebackground="#29435D", relief="flat", font=("Segoe UI", 9, "bold"), padx=12, pady=10).pack(anchor="w", side="bottom")
        return box

    def write_log(self, line):
        self.log.configure(state="normal")
        self.log.insert("end", line + "\n")
        self.log.see("end")
        self.log.configure(state="disabled")

    def update_apk_label(self):
        if self.apk_path and self.apk_path.exists():
            self.apk_label.config(text=f"APK: {self.apk_path.name}  •  {self.apk_path.stat().st_size // (1024*1024)} MB")
        else:
            self.apk_label.config(text="APK: не выбран")

    def import_apk(self):
        chosen = filedialog.askopenfilename(title="Выбери Android APK", filetypes=[("Android APK", "*.apk")])
        if not chosen:
            return
        src = Path(chosen)
        target = APK_DIR / src.name
        try:
            if src.resolve() != target.resolve():
                if target.exists():
                    target.unlink()
                shutil.copy2(src, target)
            self.apk_path = target
            self.save_settings()
            self.update_apk_label()
            self.write_log(f"APK сохранён в библиотеке: {target.name}")
            messagebox.showinfo(APP, "APK скопирован в библиотеку NEXORA. Повторно выбирать его не потребуется.")
        except Exception as exc:
            messagebox.showerror(APP, f"Не удалось сохранить APK: {exc}")


    def prepare_runtime(self):
        if self.runtime_busy:
            return
        self.sdk_root = find_sdk_root()
        self.sdkmanager = find_sdk_tool(self.sdk_root, "sdkmanager")
        self.avdmanager = find_sdk_tool(self.sdk_root, "avdmanager")
        self.emulator = (self.sdk_root / "emulator" / "emulator.exe") if self.sdk_root else None
        if not messagebox.askyesno(APP, "NEXORA сама загрузит официальные Android Command-line Tools, Java Runtime, Android Emulator и образ Android 15 с Google Play. Понадобится около 3–5 ГБ свободного места и аппаратная виртуализация (WHPX/Hyper-V). Перед установкой нужно будет принять лицензии Android SDK. Продолжить?"):
            return
        self.runtime_busy = True
        self.status.config(text="ГОТОВИМ ANDROID-СРЕДУ…", fg=BLUE)
        threading.Thread(target=self.runtime_setup_worker, daemon=True).start()

    def sdk_command(self, tool, args, input_text=None, timeout=7200):
        env = os.environ.copy()
        java = shutil.which("java")
        java_candidates = [
            (Path(self.java_home) / "bin" / "java.exe") if self.java_home else Path("__no_java_home__"),
            Path(os.environ.get("JAVA_HOME", "")) / "bin" / "java.exe",
            Path(r"C:\Program Files\Android\Android Studio\jbr\bin\java.exe"),
            Path(r"C:\Program Files\Android\Android Studio\jre\bin\java.exe"),
        ]
        java_path = next((p for p in java_candidates if str(p) and p.is_file()), None)
        if java_path:
            env["JAVA_HOME"] = str(java_path.parent.parent)
            env["PATH"] = str(java_path.parent) + os.pathsep + env.get("PATH", "")
        elif not java:
            raise RuntimeError("Для Android SDK нужен Java Runtime. Установи Android Studio (она включает Java), затем повтори настройку.")
        command = '"' + str(tool) + '" --sdk_root="' + str(self.sdk_root) + '" ' + " ".join(args)
        result = subprocess.run(["cmd.exe", "/d", "/s", "/c", command], input=input_text, capture_output=True, text=True, timeout=timeout, env=env, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        if result.returncode != 0:
            raise RuntimeError((result.stderr or result.stdout or "Команда Android SDK завершилась ошибкой.")[-2500:])
        return result.stdout


    def download_file(self, url, target):
        target = Path(target)
        target.parent.mkdir(parents=True, exist_ok=True)
        request = urllib.request.Request(url, headers={"User-Agent": "NEXORA-BEDROCK-PC/0.3"})
        with urllib.request.urlopen(request, timeout=60) as response, open(target, "wb") as output:
            total = int(response.headers.get("Content-Length", "0") or 0)
            done = 0
            while True:
                chunk = response.read(1024 * 1024)
                if not chunk:
                    break
                output.write(chunk)
                done += len(chunk)
                if total:
                    pct = int(done * 100 / total)
                    self.set_runtime_status("ЗАГРУЗКА КОМПОНЕНТОВ: " + str(pct) + "%")
        return target

    def bootstrap_android_tools(self):
        sdk = self.sdk_root
        tools_zip = DATA / "commandlinetools-win.zip"
        tools_url = "https://dl.google.com/android/repository/commandlinetools-win-15859902_latest.zip"
        self.download_file(tools_url, tools_zip)
        stage = DATA / "cmdline-tools-stage"
        if stage.exists():
            shutil.rmtree(stage, ignore_errors=True)
        stage.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(tools_zip, "r") as archive:
            archive.extractall(stage)
        extracted = stage / "cmdline-tools"
        latest = sdk / "cmdline-tools" / "latest"
        if latest.exists():
            shutil.rmtree(latest, ignore_errors=True)
        latest.parent.mkdir(parents=True, exist_ok=True)
        shutil.move(str(extracted), str(latest))
        shutil.rmtree(stage, ignore_errors=True)
        tools_zip.unlink(missing_ok=True)
        self.sdkmanager = find_sdk_tool(sdk, "sdkmanager")
        self.avdmanager = find_sdk_tool(sdk, "avdmanager")
        if not self.sdkmanager or not self.avdmanager:
            raise RuntimeError("Не удалось распаковать Android Command-line Tools.")
        self.runtime_log("Загружаем Java Runtime 17…")
        jre_zip = DATA / "nexora-java17.zip"
        self.download_file("https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jre/hotspot/normal/eclipse", jre_zip)
        jre_dir = DATA / "java-runtime"
        if jre_dir.exists():
            shutil.rmtree(jre_dir, ignore_errors=True)
        jre_dir.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(jre_zip, "r") as archive:
            archive.extractall(jre_dir)
        jre_zip.unlink(missing_ok=True)
        java_exe = next(jre_dir.rglob("java.exe"), None)
        if not java_exe:
            raise RuntimeError("Java Runtime скачан, но java.exe не найден.")
        self.java_home = str(java_exe.parent.parent)
        self.runtime_log("Базовые инструменты NEXORA готовы. Начинаем установку Android Emulator.")

    def runtime_setup_worker(self):
        try:
            self.sdk_root.mkdir(parents=True, exist_ok=True)
            self.sdkmanager = find_sdk_tool(self.sdk_root, "sdkmanager")
            self.avdmanager = find_sdk_tool(self.sdk_root, "avdmanager")
            if not self.sdkmanager or not self.avdmanager:
                self.runtime_log("Загружаем официальные Android Command-line Tools и Java Runtime…")
                self.set_runtime_status("ЗАГРУЖАЕМ КОМПОНЕНТЫ NEXORA…")
                self.bootstrap_android_tools()
            self.runtime_log("Android SDK: принимаем лицензии после подтверждения пользователя…")
            self.sdk_command(self.sdkmanager, ["--licenses"], input_text=("y\n" * 40), timeout=600)
            self.set_runtime_status("ЗАГРУЖАЕМ ANDROID EMULATOR…")
            self.runtime_log("Загрузка Emulator, Platform Tools и Google Play system image. Это может занять время.")
            self.sdk_command(self.sdkmanager, ["--install"] + ['"' + p + '"' for p in SDK_PACKAGES], timeout=7200)
            self.emulator = self.sdk_root / "emulator" / "emulator.exe"
            self.adb = self.sdk_root / "platform-tools" / "adb.exe"
            if not self.emulator.is_file() or not self.adb.is_file():
                raise RuntimeError("Android SDK загрузился не полностью: не найдены emulator.exe или adb.exe.")
            avds = subprocess.run([str(self.emulator), "-list-avds"], capture_output=True, text=True, timeout=30, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)).stdout.splitlines()
            if AVD_NAME not in avds:
                self.set_runtime_status("СОЗДАЁМ УСТРОЙСТВО NEXORA…")
                self.sdk_command(self.avdmanager, ["create", "avd", "-n", AVD_NAME, "-k", '"' + SYSTEM_IMAGE + '"', "-d", "pixel_6"], input_text="no\n", timeout=300)
            self.set_runtime_status("ЗАПУСКАЕМ ANDROID…")
            subprocess.Popen([str(self.emulator), "-avd", AVD_NAME, "-gpu", "auto"], creationflags=getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0))
            self.runtime_log("Виртуальное устройство запущено. Ожидаем загрузку Android…")
            device = None
            for _ in range(240):
                time.sleep(3)
                state = subprocess.run([str(self.adb), "devices"], capture_output=True, text=True, timeout=15, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)).stdout
                device = next((line.split()[0] for line in state.splitlines() if line.startswith("emulator-") and "\tdevice" in line), None)
                if device:
                    prop = subprocess.run([str(self.adb), "-s", device, "shell", "getprop", "sys.boot_completed"], capture_output=True, text=True, timeout=15, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
                    if prop.stdout.strip() == "1":
                        break
                    device = None
            if not device:
                raise RuntimeError("Android Emulator не загрузился за 12 минут. Проверь виртуализацию Windows (WHPX/Hyper-V), BIOS и драйвер видеокарты.")
            self.settings["adb_path"] = str(self.adb)
            self.save_settings()
            self.runtime_log("Android готов. NEXORA подключилась к виртуальному устройству.")
            if self.apk_path and self.apk_path.exists():
                self.set_runtime_status("УСТАНАВЛИВАЕМ APK…")
                install = subprocess.run([str(self.adb), "-s", device, "install", "-r", str(self.apk_path)], capture_output=True, text=True, timeout=300, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
                if install.returncode != 0 or "Success" not in install.stdout:
                    raise RuntimeError(install.stderr or install.stdout or "Не удалось установить APK.")
                launch = subprocess.run([str(self.adb), "-s", device, "shell", "monkey", "-p", ANDROID_PACKAGE, "-c", "android.intent.category.LAUNCHER", "1"], capture_output=True, text=True, timeout=45, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
                if launch.returncode != 0:
                    raise RuntimeError("APK установлен, но не запустился. Проверь пакет com.mojang.minecraftpe и совместимость APK с образом Android x86_64.")
                self.runtime_log("APK установлен и запуск отправлен.")
            self.set_runtime_status("● ANDROID-СРЕДА ГОТОВА", GREEN)
            self.root.after(0, self.refresh)
        except Exception as exc:
            self.runtime_log("Ошибка подготовки Android: " + str(exc))
            self.set_runtime_status("НЕ УДАЛОСЬ ПОДГОТОВИТЬ ANDROID", "#FFB86B")
            self.root.after(0, lambda err=str(exc): messagebox.showerror(APP, err))
        finally:
            self.runtime_busy = False

    def set_runtime_status(self, message, color=BLUE):
        self.root.after(0, lambda: self.status.config(text=message, fg=color))

    def runtime_log(self, message):
        self.root.after(0, lambda: self.write_log(message))

    def choose_adb(self):
        chosen = filedialog.askopenfilename(title="Выбери adb.exe эмулятора", initialdir=str(self.adb.parent) if self.adb and self.adb.exists() else str(Path(os.environ.get("LOCALAPPDATA", str(Path.home()))) / "Android" / "Sdk" / "platform-tools"), filetypes=[("ADB executable", "*.exe")])
        if chosen:
            self.adb = Path(chosen)
            self.save_settings()
            self.refresh()

    def adb_run(self, *args, timeout=90):
        if not self.adb or not self.adb.exists():
            raise RuntimeError("ADB не найден. Установи Android-эмулятор и укажи его adb.exe.")
        return subprocess.run([str(self.adb), *args], capture_output=True, text=True, timeout=timeout,
                              creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))

    def refresh(self):
        self.adb = self.adb if self.adb and self.adb.exists() else find_adb()
        if self.adb:
            try:
                result = self.adb_run("devices", timeout=15)
                devices = [line.split()[0] for line in result.stdout.splitlines()[1:] if "\tdevice" in line]
                self.status.config(text=f"●  ADB НАЙДЕН • УСТРОЙСТВ: {len(devices)}", fg=GREEN if devices else "#FFB86B")
                self.write_log(f"ADB: {self.adb} | активных устройств: {len(devices)}")
            except Exception as exc:
                self.status.config(text="ADB найден, но не отвечает", fg="#FFB86B")
                self.write_log(str(exc))
        else:
            self.status.config(text="●  ANDROID-ЭМУЛЯТОР / ADB НЕ НАЙДЕН", fg="#FFB86B")
        self.save_settings()
        self.update_apk_label()

    def install_and_play(self):
        if not self.apk_path or not self.apk_path.exists():
            messagebox.showwarning(APP, "Сначала выбери APK-файл.")
            return
        if not self.adb or not self.adb.exists():
            if self.sdkmanager and self.avdmanager:
                if messagebox.askyesno(APP, "Android-среда ещё не подготовлена. Настроить её автоматически внутри NEXORA? Потребуется загрузить несколько гигабайт."):
                    self.prepare_runtime()
                return
            messagebox.showwarning(APP, "Android-среда не найдена. Нажми «ПОДГОТОВИТЬ СРЕДУ» в карточке NEXORA. Если Android SDK ещё не установлен, NEXORA откроет официальную страницу установки.")
            self.write_log("Запуск остановлен: Android Runtime ещё не настроен.")
            return
        try:
            self.status.config(text="Устанавливаем APK в эмулятор...", fg=BLUE)
            self.root.update_idletasks()
            devices_result = self.adb_run("devices", timeout=15)
            devices = [line.split()[0] for line in devices_result.stdout.splitlines()[1:] if "\tdevice" in line]
            if not devices:
                raise RuntimeError("Эмулятор не запущен или не подключён к ADB. Запусти виртуальное устройство и нажми «Проверить».")
            install = self.adb_run("-s", devices[0], "install", "-r", str(self.apk_path), timeout=240)
            self.write_log(install.stdout.strip() or install.stderr.strip())
            if install.returncode != 0 or "Success" not in install.stdout:
                raise RuntimeError(install.stderr or install.stdout or "Установка APK завершилась ошибкой.")
            launch = self.adb_run("-s", devices[0], "shell", "monkey", "-p", ANDROID_PACKAGE, "-c", "android.intent.category.LAUNCHER", "1", timeout=30)
            self.write_log(launch.stdout.strip() or launch.stderr.strip())
            if launch.returncode != 0:
                raise RuntimeError("APK установился, но запуск Minecraft не удался. Проверь, что внутри APK действительно Minecraft Bedrock (com.mojang.minecraftpe).")
            self.status.config(text="●  APK УСТАНОВЛЕН И ЗАПУЩЕН", fg=GREEN)
            self.write_log("Запуск отправлен в Android-эмулятор.")
        except Exception as exc:
            self.status.config(text="Не удалось запустить APK", fg="#FFB86B")
            self.write_log(f"Ошибка: {exc}")
            messagebox.showerror(APP, str(exc))

    def open_library(self):
        os.startfile(str(APK_DIR))

if __name__ == "__main__":
    root = tk.Tk()
    Nexora(root)
    root.mainloop()
