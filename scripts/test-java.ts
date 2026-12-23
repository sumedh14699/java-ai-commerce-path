/**
 * Runs the Java examples' tests through the Maven Wrapper.
 *
 *   npm run test:java              # mvnw test
 *   npm run test:java -- -Dtest=X  # extra Maven arguments
 *
 * Needs JDK 21 or newer. It uses JAVA_HOME when that is new enough, then
 * `java` on the PATH, then a JDK under ~/.jdks (where IDEs and portable
 * installs put them). It fails with a clear message otherwise.
 */
import { spawnSync } from 'node:child_process';
import { existsSync, readdirSync } from 'node:fs';
import { homedir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const REQUIRED_MAJOR = 21;
const isWindows = process.platform === 'win32';
const root = dirname(dirname(fileURLToPath(import.meta.url)));
const examples = join(root, 'examples');

function javaMajor(javaExecutable: string): number | null {
  const result = spawnSync(javaExecutable, ['-version'], { encoding: 'utf8' });
  if (result.error || result.status !== 0) return null;
  const match = /version "(\d+)(?:\.(\d+))?/.exec(`${result.stderr}${result.stdout}`);
  if (!match) return null;
  const first = Number(match[1]);
  return first === 1 ? Number(match[2]) : first;
}

function javaIn(home: string): string {
  return join(home, 'bin', isWindows ? 'java.exe' : 'java');
}

function findJavaHome(): { home: string | null; major: number } | null {
  const fromEnv = process.env.JAVA_HOME;
  if (fromEnv && existsSync(javaIn(fromEnv))) {
    const major = javaMajor(javaIn(fromEnv));
    if (major !== null && major >= REQUIRED_MAJOR) return { home: fromEnv, major };
  }
  const onPath = javaMajor('java');
  if (onPath !== null && onPath >= REQUIRED_MAJOR) return { home: null, major: onPath };

  const jdks = join(homedir(), '.jdks');
  if (existsSync(jdks)) {
    const candidates = readdirSync(jdks)
      .map((name) => join(jdks, name))
      .filter((home) => existsSync(javaIn(home)))
      .map((home) => ({ home, major: javaMajor(javaIn(home)) ?? 0 }))
      .filter((c) => c.major >= REQUIRED_MAJOR)
      .sort((a, b) => a.major - b.major);
    const best = candidates.find((c) => c.major === REQUIRED_MAJOR) ?? candidates[0];
    if (best) return best;
  }
  return null;
}

const java = findJavaHome();
if (!java) {
  console.error(
    `test:java needs JDK ${REQUIRED_MAJOR} or newer. Install one (for example Eclipse Temurin ${REQUIRED_MAJOR}) ` +
      'and set JAVA_HOME to it.',
  );
  process.exit(1);
}

const env = { ...process.env };
if (java.home) env.JAVA_HOME = java.home;
console.log(`Using Java ${java.major}${java.home ? ` from ${java.home}` : ' from PATH'}`);

const extraArgs = process.argv.slice(2);
const mavenArgs = ['-B', '--no-transfer-progress', 'test', ...extraArgs];

// Node refuses to spawn .cmd files without a shell. With a shell, run from the
// examples folder so the repository path (which may contain spaces) is never
// part of the command line.
const result = isWindows
  ? spawnSync('.\\mvnw.cmd', mavenArgs, { cwd: examples, env, stdio: 'inherit', shell: true })
  : spawnSync('./mvnw', mavenArgs, { cwd: examples, env, stdio: 'inherit' });

if (result.error) {
  console.error(result.error.message);
  process.exit(1);
}
process.exit(result.status ?? 1);
