// Builds the dragon as a real Blockbench GeckoLib project, using web Blockbench + the official
// "GeckoLib Models & Animations" plugin in a headless browser.
//
//   1. imports src/main/resources/assets/age_of_dragons/geo/entity/dragon.geo.json (from tools/model/build_dragon.py)
//   2. converts the project to the GeckoLib format, adds the tier textures and the animations
//   3. saves blockbench/dragon.bbmodel                     <- open this in Blockbench to keep editing
//   4. re-exports geo + animation JSON through Blockbench's GeckoLib export into the mod's assets
//   5. renders preview PNGs (blockbench/previews/) of every tier and a few animation poses
//
// Usage (from the repo root):  node tools/blockbench/build_bbmodel.mjs [--no-export]
// Needs Node 18+ and Playwright with Chromium (`npm install` in tools/blockbench, then `npx playwright install chromium`).
import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
let chromium;
try {
  ({ chromium } = require('playwright'));
} catch {
  ({ chromium } = require(require.resolve('playwright', { paths: [process.cwd(), '/usr/lib/node_modules', '/usr/local/lib/node_modules'] })));
}

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const ASSETS = path.join(ROOT, 'src/main/resources/assets/age_of_dragons');
const GEO = path.join(ASSETS, 'geo/entity/dragon.geo.json');
const ANIM = path.join(ASSETS, 'animations/entity/dragon.animation.json');
const TEXTURE = tier => path.join(ASSETS, `textures/entity/dragon/tier_${tier}.png`);
const OUT_DIR = path.join(ROOT, 'blockbench');
const PREVIEWS = path.join(OUT_DIR, 'previews');
const doExport = !process.argv.includes('--no-export');

const dataUrl = file => 'data:image/png;base64,' + fs.readFileSync(file).toString('base64');

const browser = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
const page = await browser.newPage({ viewport: { width: 1200, height: 900 } });
page.on('pageerror', e => console.log('[blockbench error]', e.message));

console.log('Opening web Blockbench...');
await page.goto('https://web.blockbench.net/', { waitUntil: 'load', timeout: 180000 });
await page.waitForFunction(() => window.Blockbench && window.Formats && window.Codecs, null, { timeout: 180000 });
await page.waitForTimeout(1500);

console.log('Installing the GeckoLib plugin...');
const pluginInfo = await page.evaluate(async () => {
  await Plugins.loading_promise;
  const plugin = Plugins.all.find(p => p.id === 'geckolib');
  if (!plugin) throw new Error('GeckoLib plugin not found in the Blockbench plugin repository');
  await plugin.download(true);
  for (let i = 0; i < 100 && !Formats.geckolib_model; i++) await new Promise(r => setTimeout(r, 100));
  if (!Formats.geckolib_model) throw new Error('GeckoLib format did not register');
  return { blockbench: Blockbench.version, geckolib: plugin.version };
});
console.log(`  Blockbench ${pluginInfo.blockbench}, GeckoLib plugin ${pluginInfo.geckolib}`);

console.log('Importing geometry, textures and animations...');
const result = await page.evaluate(async ({ geo, anim, textures }) => {
  const wait = ms => new Promise(r => setTimeout(r, ms));
  newProject(Formats.bedrock);
  Codecs.bedrock.parse(JSON.parse(geo), 'dragon.geo.json');
  Formats.geckolib_model.convertTo();
  Project.name = 'dragon';
  Project.model_identifier = 'dragon';
  Project.geckolib_modid = 'age_of_dragons';
  Project.geckolib_model_type = 'ENTITY';

  for (let tier = 1; tier <= textures.length; tier++) {
    const texture = new Texture({ name: `tier_${tier}.png`, path: '' }).fromDataURL(textures[tier - 1]).add(false);
    if (tier === 1) texture.setAsDefaultTexture?.();
  }
  await wait(500);
  Texture.all[0].select();
  Canvas.updateAllFaces?.();

  AnimationCodec.codecs.bedrock.loadFile({ path: 'dragon.animation.json', name: 'dragon.animation.json', content: anim });
  await wait(300);

  const bbmodel = Codecs.project.compile({ raw: false });
  const exported = {
    geo: Codecs.bedrock.compile({ raw: true }),
    animations: Animator.buildFile(null, Animation.all.map(a => a.name)),
  };
  return {
    bbmodel: typeof bbmodel === 'string' ? bbmodel : JSON.stringify(bbmodel),
    exported,
    counts: { groups: Group.all.length, cubes: Cube.all.length, textures: Texture.all.length, animations: Animation.all.length },
  };
}, {
  geo: fs.readFileSync(GEO, 'utf8'),
  anim: fs.readFileSync(ANIM, 'utf8'),
  textures: [1, 2, 3, 4, 5].map(t => dataUrl(TEXTURE(t))),
});
console.log('  imported', result.counts);

fs.mkdirSync(PREVIEWS, { recursive: true });
fs.writeFileSync(path.join(OUT_DIR, 'dragon.bbmodel'), result.bbmodel);
console.log('Saved blockbench/dragon.bbmodel');

if (doExport) {
  fs.writeFileSync(GEO, JSON.stringify(result.exported.geo, null, 2) + '\n');
  fs.writeFileSync(ANIM, JSON.stringify(result.exported.animations, null, 2) + '\n');
  console.log('Re-exported dragon.geo.json and dragon.animation.json through Blockbench');
}

// ---------------------------------------------------------------- previews
async function setView(position, target) {
  await page.evaluate(({ position, target }) => {
    Preview.selected.loadAnglePreset({ position, target });
    Preview.selected.render?.();
  }, { position, target });
  await page.waitForTimeout(400);
}

async function shoot(name) {
  const canvas = await page.$('#preview canvas, .preview canvas');
  await (canvas || page).screenshot({ path: path.join(PREVIEWS, name) });
  console.log('  preview', name);
}

await page.evaluate(() => {
  // Plain backdrop: hide the grid and other helpers.
  for (const key of ['toggle_sidebars', 'toggle_all_grids']) {
    try { BarItems[key].trigger(); } catch (e) {}
  }
  Canvas.global_light_side = 0;
  Modes.options.edit.select();
  Outliner.selected.length = 0;
  updateSelection();
});

console.log('Rendering previews...');
for (let tier = 1; tier <= 5; tier++) {
  await page.evaluate(t => {
    Texture.all[t - 1].select();
    Cube.all.forEach(c => c.applyTexture(Texture.all[t - 1], true));
    Canvas.updateAllFaces();
  }, tier);
  await setView([-48, 30, -62], [0, 12, 4]);
  await shoot(`tier_${tier}.png`);
}
await setView([-85, 14, 2], [0, 14, 2]);
await shoot('side_rest.png');

const poses = [
  ['animation.dragon.idle', 1.0, 'pose_idle.png', [-48, 30, -62]],
  ['animation.dragon.idle', 1.0, 'pose_idle_top.png', [0, 95, 1]],
  ['animation.dragon.walk', 0.25, 'pose_walk.png', [-85, 14, 2]],
  ['animation.dragon.fly', 0.3, 'pose_fly_a.png', [-50, 45, -70]],
  ['animation.dragon.fly', 0.9, 'pose_fly_b.png', [-50, 45, -70]],
  ['animation.dragon.hover', 0.2, 'pose_hover.png', [-60, 25, -60]],
  ['animation.dragon.breath', 0.2, 'pose_breath.png', [-85, 14, -10]],
  ['animation.dragon.roar', 1.0, 'pose_roar.png', [-55, 30, -65]],
];
await page.evaluate(() => {
  Texture.all[0].select();
  Cube.all.forEach(c => c.applyTexture(Texture.all[0], true));
  Canvas.updateAllFaces();
  Modes.options.animate.select();
});
for (const [name, time, file, cam] of poses) {
  await page.evaluate(({ name, time }) => {
    const animation = Animation.all.find(a => a.name === name);
    animation.select();
    Timeline.setTime(time);
    Animator.preview();
  }, { name, time });
  await setView(cam, [0, 14, 4]);
  await shoot(file);
}

await browser.close();
console.log('Done.');
