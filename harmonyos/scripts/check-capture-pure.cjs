#!/usr/bin/env node
// Runs production ETS data/layout code. Native SDK access throws rather than being simulated.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ts = require(process.env.TYPESCRIPT_PATH || '/Applications/DevEco-Studio.app/Contents/tools/hvigor/hvigor/node_modules/typescript/lib/typescript.js');
const root = path.resolve(__dirname, '../entry/src/main/ets/core');
const cache = new Map();
const allowed = new Set(['Models', 'BuildVariant', 'WatermarkRenderer', 'CameraLayout', 'WindowGeometry', 'DeviceLayoutProfile', 'ImageProcessor', 'CameraCapability', 'PhotoOrientation']);
function load(name) {
  if (cache.has(name)) return cache.get(name).exports;
  const module = { exports: {} }; cache.set(name, module);
  const file = path.join(root, name + '.ets');
  const compiled = ts.transpileModule(fs.readFileSync(file, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2021 }, reportDiagnostics: true
  });
  assert.deepEqual(compiled.diagnostics.filter(d => d.category === ts.DiagnosticCategory.Error), [], name + ' syntax');
  const req = dependency => {
    const next = path.basename(dependency);
    if (dependency.startsWith('.') && allowed.has(next)) return load(next);
    return new Proxy({}, { get() { throw new Error('Native dependency accessed: ' + dependency); } });
  };
  vm.runInNewContext('(function(require,module,exports){' + compiled.outputText + '\n})', {}, { filename: file })(req, module, module.exports);
  return module.exports;
}
const {enableOpticalStabilization} = load('CameraEnhancement');
let applied = 0;
const enable = () => { applied++; };
const unavailable = () => { throw new Error('unavailable'); };
assert.equal(enableOpticalStabilization(23, () => true, enable), false);
assert.equal(enableOpticalStabilization(24, () => false, enable), false);
assert.equal(enableOpticalStabilization(24, unavailable, enable), false);
assert.equal(enableOpticalStabilization(24, () => true, unavailable), false);
assert.equal(applied, 0);
assert.equal(enableOpticalStabilization(24, () => true, enable), true);
assert.equal(applied, 1);
const camCap = load('CameraCapability');
assert.equal(camCap.buildSessionZoomPresets(1, 10, 1).join(','), '1');
assert.equal(camCap.buildSessionZoomPresets(0.6, 10, 1).join(','), '0.6,1');
assert.equal(camCap.zoomPresetsWithLensEvidence([0.6, 1, 2, 3, 5, 10], [1, 5]).join(','), '0.6,1,5');
assert.equal(camCap.zoomPresetsWithLensEvidence([0.6, 1, 2, 3], [0.54, 1]).join(','), '0.54,1');
const logicalLens = new camCap.CameraLensCapability();
logicalLens.logical = true;
logicalLens.constituentEquivalentFocalLengths = [13, 24, 120];
assert.equal(camCap.matchedLogicalLensZoomPresets(logicalLens, 0.54, 10, 1, [0.54, 1, 2, 3, 5, 10], [13, 24, 48, 72, 120, 240]).join(','), '0.54,1,5');
const models = load('Models');
const settings = new models.Settings();
assert.equal(settings.photoQuality, 4);
for (const photoQuality of [0, 1, 2, 3]) {
  const upgraded = new models.Settings();
  models.restoreCapturePreferences(upgraded, {photoQuality, guideDone: true});
  assert.equal(upgraded.photoQuality, 4);
  assert.equal(upgraded.guideDone, false);
  upgraded.photoQuality = photoQuality;
  upgraded.guideDone = true;
  const reopened = new models.Settings();
  models.restoreCapturePreferences(reopened, JSON.parse(JSON.stringify(upgraded)));
  assert.equal(reopened.photoQuality, photoQuality);
  assert.equal(reopened.editQuality, photoQuality);
  assert.equal(reopened.guideDone, true);
}
assert.equal(settings.snapshotEnabled, true);
assert.equal(settings.snapshotShutterSpeed, 250);
assert.equal(settings.albumOriginal, false);
const old = new models.Watermark();
old.fields = [new models.Field('custom_note', '备注', '保留'), new models.Field('project', '自定义工程标题', '现场工程')];
old.fields[1].enabled = false;
const migrated = models.migrateWatermarkFields(old);
const again = models.migrateWatermarkFields(migrated);
assert.equal(again.fields.filter(f => f.key === 'weather').length, 1);
assert.equal(again.fields[0].key, 'custom_note');
assert.equal(again.fields[0].value, '保留');
assert.equal(again.fields[1].label, '自定义工程标题');
assert.equal(again.fields[1].enabled, false);
assert.equal(old.fields.length, 2);
const snapshot = models.captureSnapshot(new models.Project(), settings, null);
const renderer = load('WatermarkRenderer');
assert.equal(renderer.resolveFields(snapshot).some(f => f.key === 'weather'), false);
snapshot.watermark.fields.find(f => f.key === 'weather').value = '小雨 16℃';
assert.equal(renderer.resolveFields(snapshot).find(f => f.key === 'weather').value, '小雨 16℃');
const frozen = JSON.parse(JSON.stringify(snapshot));
settings.watermark.fields.find(f => f.key === 'weather').value = '晴 20℃';
assert.equal(renderer.resolveFields(frozen).find(f => f.key === 'weather').value, '小雨 16℃');
const layout = load('CameraLayout');
// Screen rotation must be converted to the opposite device angle before PhotoOutput.
for (const [screen, device] of [[0, 0], [90, 270], [180, 180], [270, 90]]) {
  assert.equal(layout.photoDeviceDegrees(screen), device, 'photo angle for display ' + screen);
}
assert.equal(layout.photoDeviceDegrees(layout.captureDegrees('LEFT', 0, 0)), 270);
assert.equal(layout.photoDeviceDegrees(layout.captureDegrees('RIGHT', 0, 0)), 90);
assert.equal(layout.photoDeviceDegrees(layout.captureDegrees('PORTRAIT', 270, 270)), 0);
for (const width of [280, 320, 360, 400, 600]) {
  const geometry = layout.cameraLayout(width, 900, 3 / 4);
  assert.ok(Math.abs(geometry.previewWidth / geometry.previewHeight - 3 / 4) < .001);
  if (width < 368) assert.ok(geometry.toolbarHeight >= 104, 'four tools and project chip need two rows');
}
// The tablet dock must use its measured content height, not the old 184vp cap.
const tabletPortrait = layout.cameraLayout(674, 1044, 3 / 4, false, -1, 0, false, 1, [], 1, false, 248);
assert.ok(tabletPortrait.controlsHeight >= 248, 'tablet bottom controls need their complete measured height');
assert.ok(tabletPortrait.previewY + tabletPortrait.previewHeight <= tabletPortrait.controlsY + .001);
assert.equal(tabletPortrait.controlsY + tabletPortrait.controlsHeight, 1044);
assert.equal(layout.portraitControlsShareModeRow(320, 1), false, 'narrow portrait modes need their own row');
assert.equal(layout.portraitControlsShareModeRow(360, 1), true);
const landscapeTablet = layout.cameraLayout(1078, 674, 4 / 3, false, -1, 0, false, 1, [], 1, false, 0, true);
assert.equal(landscapeTablet.toolbarY, landscapeTablet.previewY);
assert.equal(landscapeTablet.toolbarHeight, landscapeTablet.previewHeight);
assert.equal(landscapeTablet.controlsY, landscapeTablet.previewY);
assert.equal(landscapeTablet.controlsHeight, landscapeTablet.previewHeight);
for (const [w, h, ratio] of [[752, 672, 4/3], [672, 752, 3/4]]) {
  const crease = new (load('WindowGeometry').WindowRect)(0, h/2-4, w, 8);
  const expanded = layout.cameraLayout(w, h, ratio, false, -1, 0, false, 1, [crease], 1, false, 0, false, true);
  assert.equal(expanded.side, true);
  assert.equal(expanded.hover, false);
  assert.equal(expanded.controlsWidth, 672*.34);
  assert.ok(expanded.previewX + expanded.previewWidth <= expanded.controlsX + .001);
  const hovering = layout.cameraLayout(w, h, ratio, false, -1, 0, false, 1, [crease]);
  assert.equal(hovering.hover, true);
  assert.equal(hovering.side, false);
}
assert.ok(models.QUALITY_EDGES[2] >= 1920);
assert.ok(models.QUALITY_JPEG[2] >= 85);
const exportTime = new Date(2026, 9, 31, 23, 59).getTime();
const project = new models.Project(); project.name = '建筑/工程';
assert.equal(models.exportZipName([project], exportTime), '建筑_工程_2026-10-31.zip');
assert.equal(models.exportZipName([project, new models.Project()], exportTime), '建筑_工程等2个工程_2026-10-31.zip');
const spacedProject = new models.Project(); spacedProject.name = ' 北区+管线 工程 ';
assert.equal(models.exportZipName([spacedProject], exportTime), '北区_管线_工程_2026-10-31.zip');
settings.watermark.fontId = 'handwriting.ttf'; settings.watermark.textColor = '#1262AE'; settings.watermark.style = 'WHITEBOARD';
const styled = models.captureSnapshot(project, settings, null);
settings.watermark.fontId = ''; settings.watermark.textColor = '';
assert.equal(styled.watermark.fontId, 'handwriting.ttf'); assert.equal(styled.watermark.textColor, '#1262AE');
assert.equal(models.STYLES.filter(style => style.id === 'WHITEBOARD').length, 1);
const edits = load('ImageProcessor');
const recipe = new edits.EditRecipe(); const step = new edits.EditStep('text');
step.mark.kind = 'text'; step.mark.text = '工程 AB123'; step.mark.fontId = 'handwriting.ttf'; step.mark.color = '#1262AE'; step.mark.whiteboard = true;
recipe.steps.push(step);
const reopened = edits.loadEditableRecipe(edits.serializeEditRecipe(recipe));
assert.equal(reopened.steps[0].mark.fontId, 'handwriting.ttf'); assert.equal(reopened.steps[0].mark.color, '#1262AE'); assert.equal(reopened.steps[0].mark.whiteboard, true);
const legacy = edits.loadEditableRecipe('{"steps":[{"kind":"text","mark":{"kind":"text","text":"旧记录","x":0.2,"y":0.3}}]}');
assert.equal(legacy.steps[0].mark.fontId, ''); assert.equal(legacy.steps[0].mark.whiteboard, false);
console.log('PASS: capture defaults; weather migration; frozen snapshots; narrow-screen toolbar; export naming; frozen text appearance; editable style round-trip; legacy recipe defaults');

// Presentation changes are frozen with each capture and preserve explicit empty titles.
const wm = new models.Watermark();
assert.equal(models.styleTitle(wm, 'INFO_BOARD'), '工程施工现场留档记录');
models.setStyleTitle(wm, 'INFO_BOARD', '  ');
assert.equal(models.styleTitle(wm, 'INFO_BOARD'), '');
assert.equal(models.styleTitle(wm, 'INSPECTION'), '巡检记录');
models.setStyleTitle(wm, 'INFO_BOARD', undefined);
assert.equal(models.styleTitle(wm, 'INFO_BOARD'), '工程施工现场留档记录');
const dated = models.captureSnapshot(new models.Project(), settings, null);
dated.watermark.dateOnly = true;
const time = renderer.resolveFields(dated).find(f => f.key === 'time');
assert.equal(time.value, models.watermarkTimeText(dated.timestamp).split(' ')[0]);
dated.addressIsAutomatic = true;
dated.address = '完整地址';
dated.watermark.addressProvince = false;
dated.watermark.addressCity = false;
dated.watermark.addressDistrict = false;
dated.watermark.addressDetail = false;
assert.equal(renderer.resolveFields(dated).some(f => f.key === 'address'), false);

// Gravity orientation is stable across flat samples and boundary jitter.
const orientation = load('PhotoOrientation');
const gravity = new orientation.GravityPhotoOrientation();
gravity.update(0,9,0,1000); gravity.update(0,9,0,1200);
assert.equal(gravity.current(1200), 0);
gravity.update(0,0,9,1300);
assert.equal(gravity.current(2800), -1);
gravity.update(-9,0,0,3000); gravity.update(-9,0,0,3200);
assert.equal(gravity.current(3200), 90);
gravity.update(-6,7,0,3300);
assert.equal(gravity.current(3300), 90);
gravity.update(9,0,0,3400); gravity.update(9,0,0,3600);
assert.equal(gravity.current(3600), 270);
gravity.reset(); assert.equal(gravity.current(3600), -1);
let supplied = [];
const fallback = angle => {supplied.push(angle); return 180;};
assert.equal(orientation.decidePhotoRotation(23,true,90,270,()=>0,fallback).rotation,0);
assert.equal(supplied.length,0);
assert.equal(orientation.decidePhotoRotation(22,true,90,270,()=>0,fallback).source,'gravity');
assert.equal(supplied.pop(),270);
assert.equal(orientation.decidePhotoRotation(23,true,90,-1,()=>999,fallback).source,'display');
assert.equal(supplied.pop(),90);
assert.equal(orientation.decidePhotoRotation(23,true,90,270,()=>{throw Error();},fallback).source,'gravity');
supplied = [];
assert.equal(orientation.decidePhotoRotation(23,false,90,270,()=>0,fallback).source,'display');
assert.equal(supplied.pop(),90);

// Automatic address filtering never exposes unselected components.
dated.watermark.addressCity = true;
assert.equal(renderer.resolveFields(dated).some(f=>f.key==='address'),false);
dated.fix={latitude:0,longitude:0,addressParts:{province:'省',city:'市',district:'区',detail:'路'}};
assert.equal(renderer.resolveFields(dated).find(f=>f.key==='address').value,'市');
dated.addressIsAutomatic=false;
assert.equal(renderer.resolveFields(dated).find(f=>f.key==='address').value,'完整地址');
dated.addressIsAutomatic=true;
dated.watermark.fields.find(f=>f.key==='address').value='手填';
assert.equal(renderer.resolveFields(dated).find(f=>f.key==='address').value,'手填');
console.log('PASS: photo orientation routing, gravity stability and address filtering');

// Exercise the production painter with a recording canvas.
function recordingCanvas() {
  const calls=[];
  const ctx={
    measureText:t=>({width:Array.from(t).length*12, fontBoundingBoxAscent:12, fontBoundingBoxDescent:3}),
    save(){},restore(){},beginPath(){},moveTo(){},lineTo(){},quadraticCurveTo(){},closePath(){},
    fill(){calls.push('background');},fillRect(){calls.push('decoration');},
    strokeRect(){calls.push('border');},strokeText(t){calls.push('outline:'+t);},
    fillText(t){calls.push('text:'+t);}
  };
  return {ctx,calls};
}
for(const opacity of [0,.3,1]){
  const snap=models.captureSnapshot(new models.Project(),settings,null);
  snap.watermark.style='INFO_BOARD'; snap.watermark.opacity=opacity;
  models.setStyleTitle(snap.watermark,'INFO_BOARD',' ');
  const {ctx,calls}=recordingCanvas();
  const result=renderer.paintWatermark(ctx,1080,1440,snap);
  assert.equal(result.header,0);
  assert.equal(calls.includes('background'),opacity>0);
  assert.equal(calls.some(c=>c.startsWith('outline:')),opacity<=.3);
  assert.equal(result.lines.some(l=>l.role==='heading'),false);
}
console.log('PASS: transparent watermark painting and hidden title layout');
assert.equal(orientation.photoSceneRatio(180),3/4);
assert.equal(orientation.photoSceneRatio(90),4/3);
assert.equal(orientation.photoSceneRatio(270),4/3);
assert.equal(orientation.photoPixelRatio(3000,4000),3/4);
assert.equal(orientation.photoPixelRatio(4000,3000),4/3);
{
const project=new models.Project();
project.id=7;project.name='旧工程';project.updated=10;
const oldKey=models.projectRenderKey(project);
const oldSnapshot=models.captureSnapshot(project,settings,null);
project.name='新工程';project.updated=11;
assert.notEqual(models.projectRenderKey(project),oldKey);
const newSnapshot=models.captureSnapshot(project,settings,null);
assert.equal(oldSnapshot.project,'旧工程');
assert.equal(newSnapshot.project,'新工程');
assert.equal(new models.Snapshot().autoPhotoRatio,false);
console.log('PASS: frame ratios, project render keys and snapshot isolation');
}
{
const snap=models.captureSnapshot(new models.Project(),settings,null);
snap.watermark.dateOnly=true;
const field=snap.watermark.fields.find(f=>f.key==='time');
field.value='2025.03.04 12:34:56';
assert.equal(renderer.resolveFields(snap).find(f=>f.key==='time').value,'2025.03.04');
assert.equal(field.value,'2025.03.04 12:34:56');
field.value='现场时间待定';
assert.equal(renderer.resolveFields(snap).find(f=>f.key==='time').value,'现场时间待定');
}
{
const expected=['','2026','12.26','2026.12.26','22:38','2026 22:38','12.26 22:38','2026.12.26 22:38',
  '07秒','2026 07秒','12.26 07秒','2026.12.26 07秒','22:38:07','2026 22:38:07','12.26 22:38:07','2026.12.26 22:38:07'];
for(let mask=0;mask<16;mask++)assert.equal(models.formatWatermarkTime('2026.12.26 22:38:07',mask),expected[mask]);
assert.equal(models.timeMask({dateOnly:true}),3);
assert.equal(models.timeMask({}),15);
assert.equal(models.formatWatermarkTime('自定义时间',3),'自定义时间');
assert.equal(models.formatWatermarkTime('custom-time',0),'');
const snap=models.captureSnapshot(new models.Project(),settings,null);
snap.watermark.timeMask=0;
assert.equal(renderer.resolveFields(snap).some(f=>f.key==='time'),false);
}
assert.equal(camCap.lensRoleFromPublicFacts(3,[24,70]),'UNKNOWN');
for(const value of ['2026-12-26T22:38:07','2026/12/26 22:38:07','2026.12.26 22:38:07']) {
  assert.equal(models.formatWatermarkTime(value,15),value);
}


{
const known=new camCap.CameraMetadataQuality();known.logical=true;known.members=2;known.equivalentCount=2;
const empty=new camCap.CameraMetadataQuality();empty.explicitType=true;
assert.equal(camCap.preferCameraMetadata(empty,known),false);
assert.equal(camCap.preferCameraMetadata(known,empty),true);
const richer=new camCap.CameraMetadataQuality();richer.logical=true;richer.members=3;
assert.equal(camCap.preferCameraMetadata(richer,known),true);
richer.members=2;richer.equivalentCount=3;
assert.equal(camCap.preferCameraMetadata(richer,known),true);
empty.explicitType=false;const typed=new camCap.CameraMetadataQuality();typed.explicitType=true;
assert.equal(camCap.preferCameraMetadata(typed,empty),true);
}
