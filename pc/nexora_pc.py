import os
import subprocess
import tkinter as tk
from tkinter import messagebox
from pathlib import Path
import webbrowser

APP_NAME = "NEXORA BEDROCK PC"
STORE_URL = "https://www.minecraft.net/en-us/download"
BG, PANEL, PANEL2, BLUE = "#0D1B2B", "#14263A", "#1A3048", "#4DA6FF"
WHITE, MUTED, GREEN = "#FFFFFF", "#A9B8C8", "#55D69E"

class NexoraApp:
    def __init__(self, root):
        self.root = root
        root.title(APP_NAME)
        root.geometry("1000x680")
        root.minsize(850, 580)
        root.configure(bg=BG)
        self.package = None
        self.build_ui()
        self.refresh_status()

    def build_ui(self):
        top = tk.Frame(self.root, bg=BG)
        top.pack(fill="x", padx=30, pady=(24, 12))
        tk.Label(top, text="NEXORA", fg=WHITE, bg=BG, font=("Segoe UI", 27, "bold")).pack(side="left")
        tk.Label(top, text="BEDROCK / WINDOWS", fg=BLUE, bg=BG, font=("Segoe UI", 10, "bold")).pack(side="left", padx=16, pady=(12, 0))
        tk.Label(top, text="PC EDITION • 0.1.0", fg=MUTED, bg=BG, font=("Segoe UI", 9)).pack(side="right", pady=16)

        hero = tk.Frame(self.root, bg=PANEL, highlightthickness=1, highlightbackground="#29435D")
        hero.pack(fill="x", padx=30, pady=14)
        tk.Label(hero, text="ТВОЙ МИР. ТВОИ ПРАВИЛА.", fg=WHITE, bg=PANEL, font=("Segoe UI", 24, "bold")).pack(anchor="w", padx=28, pady=(25, 4))
        tk.Label(hero, text="Управляй установленной Minecraft Bedrock Edition из одного места.", fg=MUTED, bg=PANEL, font=("Segoe UI", 11)).pack(anchor="w", padx=28)
        self.status = tk.Label(hero, text="Проверяем Minecraft...", fg=BLUE, bg=PANEL, font=("Segoe UI", 11, "bold"))
        self.status.pack(anchor="w", padx=28, pady=(20, 4))
        self.version = tk.Label(hero, text="Версия: —", fg=MUTED, bg=PANEL, font=("Segoe UI", 10))
        self.version.pack(anchor="w", padx=28, pady=(0, 20))

        actions = tk.Frame(hero, bg=PANEL)
        actions.pack(fill="x", padx=28, pady=(0, 26))
        self.play_btn = tk.Button(actions, text="▶  ИГРАТЬ", command=self.launch_game, bg=BLUE, fg="#071321", activebackground="#78BBFF", relief="flat", font=("Segoe UI", 13, "bold"), padx=30, pady=13, cursor="hand2")
        self.play_btn.pack(side="left")
        tk.Button(actions, text="↻  ПРОВЕРИТЬ", command=self.refresh_status, bg=PANEL2, fg=WHITE, activebackground="#29435D", relief="flat", font=("Segoe UI", 10, "bold"), padx=22, pady=13, cursor="hand2").pack(side="left", padx=12)

        grid = tk.Frame(self.root, bg=BG)
        grid.pack(fill="both", expand=True, padx=30, pady=8)
        self.card(grid, "📦  ДОПОЛНЕНИЯ", "Открыть папки resource_packs и behavior_packs.", "ОТКРЫТЬ ПАПКУ", self.open_addons).pack(side="left", fill="both", expand=True, padx=(0, 8))
        self.card(grid, "🌐  ОФИЦИАЛЬНАЯ ИГРА", "Установка и обновление через Microsoft Store / Minecraft.", "ОТКРЫТЬ СТРАНИЦУ", self.open_official).pack(side="left", fill="both", expand=True, padx=8)
        self.card(grid, "⚙  ПАПКА ИГРЫ", "Открыть локальные данные Minecraft, если они доступны.", "ОТКРЫТЬ ДАННЫЕ", self.open_game_data).pack(side="left", fill="both", expand=True, padx=(8, 0))
        tk.Label(self.root, text="NEXORA — менеджер и лаунчер. Для запуска требуется официально установленная игра и аккаунт с правом доступа.", fg=MUTED, bg=BG, font=("Segoe UI", 8), wraplength=900).pack(side="bottom", pady=18)

    def card(self, parent, title, desc, button, command):
        box = tk.Frame(parent, bg=PANEL, highlightthickness=1, highlightbackground="#29435D", padx=18, pady=18)
        tk.Label(box, text=title, fg=WHITE, bg=PANEL, font=("Segoe UI", 12, "bold")).pack(anchor="w")
        tk.Label(box, text=desc, fg=MUTED, bg=PANEL, font=("Segoe UI", 9), wraplength=220, justify="left").pack(anchor="w", pady=(12, 20))
        tk.Button(box, text=button, command=command, bg=PANEL2, fg=BLUE, activebackground="#29435D", relief="flat", font=("Segoe UI", 9, "bold"), padx=12, pady=10, cursor="hand2").pack(anchor="w", side="bottom")
        return box

    def powershell(self, command):
        return subprocess.run(["powershell", "-NoProfile", "-Command", command], capture_output=True, text=True, timeout=15, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))

    def refresh_status(self):
        try:
            result = self.powershell("Get-AppxPackage -Name Microsoft.MinecraftUWP | Select-Object -First 1 -ExpandProperty PackageFullName")
            name = result.stdout.strip()
            if name:
                self.package = name
                self.status.config(text="●  MINECRAFT BEDROCK НАЙДЕНА", fg=GREEN)
                self.version.config(text="Пакет: " + name)
                self.play_btn.config(state="normal")
            else:
                self.package = None
                self.status.config(text="●  MINECRAFT НЕ НАЙДЕНА", fg="#FFB86B")
                self.version.config(text="Установи игру официальным способом, затем нажми «Проверить».")
                self.play_btn.config(state="disabled")
        except Exception as exc:
            self.status.config(text="Не удалось проверить установку", fg="#FFB86B")
            self.version.config(text=str(exc))
            self.play_btn.config(state="disabled")

    def launch_game(self):
        if not self.package:
            messagebox.showinfo(APP_NAME, "Сначала установи Minecraft Bedrock официально.")
            return
        try:
            subprocess.Popen(["explorer.exe", "shell:AppsFolder\\Microsoft.MinecraftUWP_8wekyb3d8bbwe!App"])
        except Exception as exc:
            messagebox.showerror(APP_NAME, "Не удалось открыть игру:\n" + str(exc))

    def open_official(self):
        webbrowser.open(STORE_URL)

    def open_game_data(self):
        path = Path(os.environ.get("LOCALAPPDATA", "")) / "Packages" / "Microsoft.MinecraftUWP_8wekyb3d8bbwe" / "LocalState"
        path.mkdir(parents=True, exist_ok=True)
        os.startfile(str(path))

    def open_addons(self):
        base = Path(os.environ.get("LOCALAPPDATA", "")) / "Packages" / "Microsoft.MinecraftUWP_8wekyb3d8bbwe" / "LocalState" / "games" / "com.mojang"
        (base / "resource_packs").mkdir(parents=True, exist_ok=True)
        (base / "behavior_packs").mkdir(parents=True, exist_ok=True)
        os.startfile(str(base))

if __name__ == "__main__":
    root = tk.Tk()
    NexoraApp(root)
    root.mainloop()
