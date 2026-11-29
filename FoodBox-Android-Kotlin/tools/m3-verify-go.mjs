// Reproduce cross-platform tests without writing into the desktop repository.
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';
import { deepStrictEqual } from 'node:assert';

const root = fileURLToPath(new URL('../', import.meta.url));
const reference = process.env.FOODBOX_GO_REFERENCE || path.resolve(root, '../FoodBox-Desktop-MyGo');
const output = path.join(root, 'build/m3-go-verify');
await fs.mkdir(output, { recursive: true });
const input = process.argv[2] || path.join(root, 'app/build/m3-interop/android-v3.json');
await fs.copyFile(input, path.join(output, 'android-v3.json'));
const portable = value => value.replaceAll('\\', '/');
const overlay = { Replace: {
  [portable(path.join(reference, 'internal/data/backup/m3_android_interop_test.go'))]: portable(path.join(root, 'tools/m3_interop_test.go')),
  [portable(path.join(reference, 'internal/services/sichu/m3_android_parity_test.go'))]: portable(path.join(root, 'tools/m3_planner_parity_test.go')),
} };
const overlayPath = path.join(output, 'overlay.json');
await fs.writeFile(overlayPath, JSON.stringify(overlay));
const result = spawnSync('go', ['test', '-mod=readonly', `-overlay=${overlayPath}`, './internal/data/backup', './internal/services/sichu',
  '-run', 'TestAndroidM3(RoundTrip|PlannerFixtures)', '-count=1', '-v'], {
  cwd: reference, stdio: 'inherit', env: { ...process.env, GOPROXY: 'off', GOTOOLCHAIN: 'local', FOODBOX_M3_INTEROP: output },
});
if (result.error) throw result.error;
if (result.status !== 0) process.exit(result.status || 1);
const actual = JSON.parse(await fs.readFile(path.join(output, 'planner-go.json'), 'utf8'));
const expected = JSON.parse(await fs.readFile(path.join(root, 'app/src/test/resources/m3/planner-go.json'), 'utf8'));
deepStrictEqual(actual, expected, 'Desktop planner fixtures changed; review the Kotlin port before updating expectations.');
console.log('Ten-table round trip and 13 desktop planner scenarios passed.');
