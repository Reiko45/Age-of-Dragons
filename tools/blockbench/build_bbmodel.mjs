// Builds each dragon tier as a real Blockbench GeckoLib project, using web Blockbench + the official
// "GeckoLib Models & Animations" plugin in a headless browser.
//
// For each tier N:
//   1. imports src/main/resources/assets/age_of_dragons/geo/entity/dragon_tier_N.geo.json (from tools/model/build_dragon.py)
//   2. converts the project to the GeckoLib format, adds tier_N.png and the shared animations
//   3. saves blockbench/dragon_tier_N.bbmodel                    <- open this in Blockbench to keep editing
//   4. re-exports the geo JSON (and the animation JSON, once) through Blockbench's GeckoLib export
//   5. renders preview PNGs into blockbench/previews/
//
// Usage (from the repo root):  node tools/blockbench/build_bbmodel.mjs [--no-export] [--tiers=1,2,3,4,5] [--no-poses]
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
const GEO = tier => path.join(ASSETS, `geo/entity/dragon_tier_${tier}.geo.json`);
const ANIM = path.join(ASSETS, 'animations/entity/dragon.animation.json');
const TEXTURE = tier => path.join(ASSETS, `textures/entity/dragon/tier_${tier}.png`);
const OUT_DIR = path.join(ROOT, 'blockbench');
const PREVIEWS = path.join(OUT_DIR, 'previews');
const arg = name => process.argv.find(a => a.startsWith(`--${name}=`))?.split('=')[1];
const doExport = !process.argv.includes('--no-export');
const doPoses = !process.argv.includes('--no-poses');
const TIERS = (arg('tiers') || '1,2,3,4,5').split(',').map(Number);
const NAMES = { 1: 'whelp', 2: 'drake', 3: 'wyrm', 4: 'elder_dragon', 5: 'ancient_dragon' };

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
fs.mkdirSync(PREVIEWS, { recursive: true });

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

let animationsExported = false;
for (const tier of TIERS) {
  console.log(`Tier ${tier}: importing geometry, texture and animations...`);
  const result = await page.evaluate(async ({ tier, geo, anim, texture }) => {
    const wait = ms => new Promise(r => setTimeout(r, ms));
    if (window.Project) Project.close?.(true);
    newProject(Formats.bedrock);
    Codecs.bedrock.parse(JSON.parse(geo), `dragon_tier_${tier}.geo.json`);
    Formats.geckolib_model.convertTo();
    Project.name = `dragon_tier_${tier}`;
    Project.model_identifier = `dragon_tier_${tier}`;
    Project.geckolib_modid = 'age_of_dragons';
    Project.geckolib_model_type = 'ENTITY';
    new Texture({ name: `tier_${tier}.png`, path: '' }).fromDataURL(texture).add(false);
    await wait(400);
    Texture.all[0].select();
    Canvas.updateAllFaces?.();
    AnimationCodec.codecs.bedrock.loadFile({ path: 'dragon.animation.json', name: 'dragon.animation.json', content: anim });
    await wait(300);
    Modes.options.edit.select();
    if (!window.__aodUiHidden) {
      // Plain, full-width viewport for the previews: hide the sidebars and grids once.
      for (const key of ['toggle_sidebars', 'toggle_all_grids']) {
        try { BarItems[key].trigger(); } catch (e) {}
      }
      window.__aodUiHidden = true;
    }
    return {
      bbmodel: Codecs.project.compile({ raw: false }),
      geo: Codecs.bedrock.compile({ raw: true }),
      animations: Animator.buildFile(null, Animation.all.map(a => a.name)),
      counts: { groups: Group.all.length, cubes: Cube.all.length, animations: Animation.all.length },
    };
  }, { tier, geo: fs.readFileSync(GEO(tier), 'utf8'), anim: fs.readFileSync(ANIM, 'utf8'), texture: dataUrl(TEXTURE(tier)) });
  console.log('  imported', result.counts);

  fs.writeFileSync(path.join(OUT_DIR, `dragon_tier_${tier}.bbmodel`), typeof result.bbmodel === 'string' ? result.bbmodel : JSON.stringify(result.bbmodel));
  console.log(`  saved blockbench/dragon_tier_${tier}.bbmodel`);
  if (doExport) {
    fs.writeFileSync(GEO(tier), JSON.stringify(result.geo, null, 1) + '\n');
    if (!animationsExported) {
      fs.writeFileSync(ANIM, JSON.stringify(result.animations, null, 2) + '\n');
      animationsExported = true;
    }
  }

  // Camera distance grows with the model's wingspan.
  const k = 1 + (tier - 1) * 0.12;
  const view = (x, y, z) => [x * k, y * k, z * k];
  const name = `${tier}_${NAMES[tier]}`;
  await setView(view(-100, 62, -128), [0, 26, 6]);
  await shoot(`${name}.png`);
  await setView(view(-175, 26, 4), [0, 26, 4]);
  await shoot(`${name}_side.png`);
  await setView(view(0, 200, 2), [0, 20, 2]);
  await shoot(`${name}_top.png`);
  await setView(view(-55, 42, -80), [0, 34, -40]);
  await shoot(`${name}_head.png`);

  if (doPoses) {
    const poses = [
      ['animation.dragon.idle', 1.0, 'idle', view(-100, 62, -128)],
      ['animation.dragon.idle', 1.0, 'idle_side', view(-175, 26, 4)],
      ['animation.dragon.idle', 1.0, 'idle_top', view(0, 200, 2)],
      ['animation.dragon.fly', 0.3, 'fly_down', view(-90, 80, -150)],
      ['animation.dragon.fly', 0.9, 'fly_up', view(-90, 80, -150)],
      ['animation.dragon.breath', 0.2, 'breath', view(-120, 40, -110)],
    ];
    await page.evaluate(() => Modes.options.animate.select());
    for (const [anim, time, label, cam] of poses) {
      await page.evaluate(({ anim, time }) => {
        Animation.all.find(a => a.name === anim).select();
        Timeline.setTime(time);
        Animator.preview();
      }, { anim, time });
      await setView(cam, [0, 26, 6]);
      await shoot(`${name}_pose_${label}.png`);
    }
    await page.evaluate(() => Modes.options.edit.select());
  }
}

await browser.close();
console.log('Done.');
