"""Explicit local startup probe. Uses an existing user ROM, never downloads content."""
import pathlib, tempfile, subprocess, json, re
root = pathlib.Path(__file__).resolve().parents[1]
subprocess.run(['swift', 'build'], cwd=root, check=True)
bin_dir = pathlib.Path(subprocess.check_output(['swift', 'build', '--show-bin-path'], cwd=root, text=True).strip())
config = pathlib.Path.home() / 'Library/Application Support/RetroArch/config/retroarch.cfg'
library = pathlib.Path.home() / 'Library/Application Support/SnkwzDeck/library.json'
with tempfile.TemporaryDirectory(prefix='snkwz-probe-') as folder:
    folder = pathlib.Path(folder)
    text = config.read_text()
    # Prevent probe exits from overwriting RetroArch config, histories or game save files.
    settings = {'config_save_on_exit':'false', 'history_list_enable':'false', 'core_options_save_on_exit':'false', 'content_runtime_log':'false', 'content_runtime_log_aggregate':'false'}
    for key in ['savefile_directory','savestate_directory','screenshot_directory','playlist_directory','core_options_directory','runtime_log_directory']:
        path = folder / key
        path.mkdir()
        settings[key] = json.dumps(str(path))
    for key, value in settings.items():
        pattern = '^' + re.escape(key) + r'\s*=.*$'
        text = re.sub(pattern, key + ' = ' + value, text, flags=re.M) if re.search(pattern, text, flags=re.M) else text + '\n' + key + ' = ' + value + '\n'
    copied_config = folder / 'retroarch.cfg'
    copied_config.write_text(text)
    sources = [root / 'Sources/SnkwzDeck' / name for name in ['Library.swift', 'Names.swift', 'Media.swift', 'Theme.swift', 'Navigation.swift', 'Store.swift', 'CoreCatalog.swift', 'Launch.swift', 'InputSettings.swift']]
    executable = folder / 'probe'
    subprocess.run(['swiftc','-swift-version','5','-parse-as-library','-I',str(root/'Sources/CSQLite'),*map(str,sources),str(root/'Tests/RetroArchProbe.swift'),'-o',str(executable)], check=True)
    output = root / 'diagnostics/frontend-fbneo.log'
    output.parent.mkdir(exist_ok=True)
    if output.exists(): output.unlink()
    subprocess.run([str(executable), str(bin_dir/'SnkwzDeck_SnkwzDeck.bundle'), str(library), str(folder/'app-data'), str(copied_config), str(output)], check=True, timeout=25)
