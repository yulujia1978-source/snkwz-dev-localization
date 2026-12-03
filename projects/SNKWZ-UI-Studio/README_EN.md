# SNKWZ UI Studio

**SNKWZ Visual Web Editor** · SNKWZ 网页可视化设计工作台
Author **snkwz** · Development plan **V4.0** · Extension **0.2.0**

## Install and use

1. Extract the release ZIP. In chrome://extensions, enable Developer mode, choose **Load unpacked** and select the extracted directory. You can also load the built dist directory.
2. Click the extension toolbar button on a web page. Double-click text to edit and use the property panel for styling. Use **Close and restore page** to remove live changes.
3. Open **Workspace** in the live editor or choose the extension’s **Options**. Import an HTML file, ZIP archive, a local folder or an editable .snkwzui project. Use **Pages** to switch pages and the file-plus button to add one.
4. Use **Project ZIP** to export the site source or **Editable project** to retain page histories. The folder output button writes to a destination you select and backs up matching files first.
5. Choose **Poster OCR** to open the existing poster editor. **EN / 中文** switches the web workspace language. The poster editor also offers Japanese.

For Edge, follow the same unpacked installation steps at edge://extensions. The integration was tested on Chromium for macOS. Edge, Windows and Linux still need manual verification.

The editing canvas isolates imported project scripts. To test them, extract the exported project and open it on a local static HTTP server. Live website exports contain a browser-side snapshot or a design change record.

## Build and test

Use Node.js 24 and npm. Core editing and local saves work offline after installation.

    npm ci
    npm run build
    npx playwright install chromium
    npm test
    npm run package

The baseline/dist folder contains the supplied 0.1.10 extension build. Integration source lives in src and scripts. Original TypeScript, source maps and the original build configuration were absent from the supplied archive.

- [中文说明](README.md)
- [Test report](docs/TEST_REPORT.md) and [known issues](docs/KNOWN_ISSUES.md)
- [Example site](examples/travel/index.html) and [Codex handoff](examples/handoff/CODEX.md)
