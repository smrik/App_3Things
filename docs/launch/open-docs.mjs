import { spawnSync } from 'node:child_process'
import { existsSync, lstatSync, readFileSync, unlinkSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const docs = fileURLToPath(new URL('../', import.meta.url))
const modules = join(docs, 'node_modules')
const pending = join(docs, '.docs-install-pending')
const windows = process.platform === 'win32'

function npm(args) {
  const options = { cwd: docs, stdio: 'inherit' }
  // npm ships as a batch file on Windows. The arguments here are fixed strings.
  const result = windows
    ? spawnSync(process.env.ComSpec || 'cmd.exe', ['/d', '/c', 'npm', ...args], options)
    : spawnSync('npm', args, options)
  if (result.error?.code === 'ENOENT' || (windows && result.status === 9009)) {
    throw new Error('Install Node.js with npm, then open this launcher again.')
  }
  if (result.error) throw result.error
  if (result.status !== 0) throw new Error(`npm ${args[0]} failed. Fix the error above and open this launcher again.`)
}

try {
  const { devDependencies } = JSON.parse(readFileSync(join(docs, 'package.json'), 'utf8'))
  if (lstatSync(modules, { throwIfNoEntry: false })?.isSymbolicLink()) {
    throw new Error('Use a regular docs/node_modules directory to keep the docs dependencies local.')
  }
  const vitepress = join(modules, '.bin', windows ? 'vitepress.cmd' : 'vitepress')
  const installed = existsSync(vitepress) && Object.keys(devDependencies).every(
    (name) => existsSync(join(modules, name, 'package.json')),
  )
  if (!installed || existsSync(pending)) {
    const command = ['package-lock.json', 'npm-shrinkwrap.json'].some(
      (name) => existsSync(join(docs, name)),
    ) ? 'ci' : 'install'
    // A failed or interrupted install can leave packages behind. Retry on the next launch.
    writeFileSync(pending, '')
    console.log('Installing docs dependencies…')
    npm([command, '--prefix', '.', '--global=false', '--workspaces=false', '--include=dev'])
    unlinkSync(pending)
  }
  const { createServer } = await import('vitepress')
  const server = await createServer(docs, { open: true })
  await server.listen()
  server.printUrls()
  process.once('SIGINT', () => server.close())
} catch (error) {
  console.error(error.message)
  process.exitCode = 1
}
