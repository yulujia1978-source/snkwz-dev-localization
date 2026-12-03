import { createWriteStream } from 'node:fs';
import { mkdir, readFile, readdir, rm } from 'node:fs/promises';
import { pipeline } from 'node:stream/promises';
import { fileURLToPath } from 'node:url';
import JSZip from 'jszip';

const root = new URL('../', import.meta.url);
const {version} = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
const release = new URL('release/', root);
const result = new URL('SNKWZ-UI-Studio-' + version + '.zip', release);
const temporary = new URL(result.href + '.tmp');
const zip = new JSZip();

async function addFiles(prefix = '') {
  for (const entry of await readdir(new URL('dist/' + prefix, root), {withFileTypes: true})) {
    if (entry.name === '.DS_Store') continue;
    const name = prefix + entry.name;
    if (entry.isDirectory()) await addFiles(name + '/');
    else if (entry.isFile()) zip.file(name, await readFile(new URL('dist/' + name, root)));
  }
}

await addFiles();
await mkdir(release, {recursive: true});
try {
  await pipeline(zip.generateNodeStream({compression: 'DEFLATE', streamFiles: true}), createWriteStream(temporary));
  const {rename} = await import('node:fs/promises');
  await rename(temporary, result);
} finally {
  await rm(temporary, {force: true});
}
console.log(fileURLToPath(result));
