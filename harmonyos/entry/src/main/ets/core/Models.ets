import { OFFLINE_BUILD } from './BuildVariant';

export class Project {
  id: number = 0;
  name: string = '';
  route: string = '';
  category: string = '建筑';
  address: string = '';
  notes: string = '';
  archived: boolean = false;
  locked: boolean = false;
  created: number = Date.now();
  updated: number = Date.now();
  count: number = 0;
  photoCount: number=0;videoCount: number=0;issueCount: number=0;
  first: number = 0;
  last: number = 0;
  categoryName: string = '建筑';
  description: string = '';
  coverMediaId: number = 0;
  watermarkTemplateId: number = 1;
  isCaptureLocked: boolean = false;
  current: boolean = false;
}
export class MediaItem {
  id: number = 0;
  projectId: number = 0;
  path: string = '';
  source: string = '';
  edited: string = '';
  albumUri: string = '';
  name: string = '';
  type: string = 'PHOTO';
  timestamp: number = Date.now();
  width: number = 0;
  height: number = 0;
  duration: number = 0;
  rotation: number = 0;
  status: string = 'READY';
  snapshot: string = '';
  issueTitle: string = '';
  issueNotes: string = '';
  severity: string = 'NORMAL';
  issueStatus: string = 'PENDING';
  contentUri: string = '';
  filePath: string = '';
  latitude: number | null = null;
  longitude: number | null = null;
  altitude: number | null = null;
  locationAccuracy: number | null = null;
  locationTimestamp: number | null = null;
  locationStatus: string = 'UNAVAILABLE';
  addressText: string = '';
  isIssue: boolean = false;
  isFavorite: boolean = false;
  createdAt: number = Date.now();
}
export class Field {
  key: string = '';
  label: string = '';
  value: string = '';
  enabled: boolean = true;
  constructor(key: string = '', label: string = '', value: string = '') {
    this.key = key; this.label = label; this.value = value;
  }
}
function defaultWatermarkFields(): Field[] {
  const elevation=new Field('elevation','海拔');
  elevation.enabled=false;
  return [new Field('project','工程名称'),new Field('category','工程类型'),new Field('time','拍摄时间'),new Field('address','现场位置'),elevation,new Field('gps','GPS定位'),new Field('user','拍摄人员'),new Field('weather','天气')];
}
export function usableAltitude(altitude: number, altitudeAccuracy: number | undefined): number | null {
  if (!Number.isFinite(altitude)) return null;
  const vertical = Number.isFinite(altitudeAccuracy) && (altitudeAccuracy as number) > 0;
  if (altitude === 0 && !vertical) return null;
  return altitude;
}
export function projectRenderKey(p: Project): string {
  return JSON.stringify([p.id,p.updated,p.name,p.route,p.category,p.address,p.notes,p.locked,p.archived,p.count,p.photoCount,p.videoCount,p.issueCount,p.first,p.last,p.coverMediaId,p.watermarkTemplateId]);
}
export class Watermark {
  titleInfo?: string;
  titleConstruction?: string;
  titleInspection?: string;
  titleAcceptance?: string;
  dateOnly?: boolean;
  timeMask?: number;
  fontId:string='';textColor:string='';
  style: string = 'CLASSIC';
  fontScale: number = 1;
  widthRatio: number = .6;
  opacity: number = 0.85;
  marginDp: number = 16;
  position: string = 'BOTTOM_LEFT';
  user: string = '';
  addressProvince: boolean = true; addressCity: boolean = true; addressDistrict: boolean = true; addressDetail: boolean = true;
  fields: Field[] = defaultWatermarkFields();
}
export function defaultStyleTitle(style:string):string|undefined {
  if(style==='INFO_BOARD')return '工程施工现场留档记录';
  if(style==='CONSTRUCTION_TABLE')return '施工记录';
  if(style==='INSPECTION')return '巡检记录';
  if(style==='ACCEPTANCE')return '工程验收 · 现场记录';
  return undefined;
}
export function editableStyleTitle(w:Watermark,style:string):string {
  const d=defaultStyleTitle(style);
  if(d===undefined)return '';
  const v=style==='INFO_BOARD'?w.titleInfo:style==='CONSTRUCTION_TABLE'?w.titleConstruction:style==='INSPECTION'?w.titleInspection:w.titleAcceptance;
  return v===undefined?d:v;
}
export function styleTitle(w:Watermark,style:string):string {
  const value=editableStyleTitle(w,style);
  return value.trim().length===0?'':value;
}
export function setStyleTitle(w:Watermark,style:string,value:string|undefined):void {
  if(style==='INFO_BOARD')w.titleInfo=value;
  else if(style==='CONSTRUCTION_TABLE')w.titleConstruction=value;
  else if(style==='INSPECTION')w.titleInspection=value;
  else if(style==='ACCEPTANCE')w.titleAcceptance=value;
}
export class WatermarkTemplate {
  fontId:string='';textColor:string='';
  id: number=0;name: string='默认模板';config: string='';updated: number=Date.now();
  styleType: string = 'CLASSIC'; fontSizeScale: number = 1; opacity: number = .85;
  widthRatio: number = .6;
  marginDp: number = 16; position: string = 'BOTTOM_LEFT'; isDefault: boolean = false;
}
export class WatermarkField {
  id: number = 0; templateId: number = 0; fieldKey: string = ''; label: string = '';
  defaultValue: string = ''; displayOrder: number = 0; isEnabled: boolean = true;
}
export class ProjectCategory {
  id: number = 0; name: string = ''; isSystemDefault: boolean = false; displayOrder: number = 0;
}
export class Issue {
  id: number = 0; projectId: number = 0; mediaId: number = 0; title: string = '';
  description: string = ''; severity: string = 'NORMAL'; status: string = 'PENDING';
  createdAt: number = Date.now(); updatedAt: number = Date.now();
}
export class Annotation {
  id: number = 0; mediaId: number = 0; annotatedContentUri: string = '';
  vectorDataJson: string = ''; createdAt: number = Date.now();
}
export class Settings {
  icon: string='D';
  templateId: number=0;
  currentProject: number = 0;
  snapshotEnabled: boolean = true;
  snapshotShutterSpeed: number = 250;
  qualityVersion: number = 1;
  photoQuality: number = 4;
  editQuality: number = 2;
  orientation: string = 'AUTO';
  albumCopy: boolean = false;
  albumOriginal: boolean = false;
  guideVersion: number = 1;
  guideDone: boolean = false;
  permissionHandled: boolean = false;
  systemPermissionsRequested: boolean = false;
  watermark: Watermark = new Watermark();
  namingPattern: string = '{project}_{date}_{time}';
  flashMode: string = 'AUTO';
  /** Play a short shutter sound when the camera accepts a photo request. */
  shutterSoundEnabled: boolean = true;
  cameraControlStyle: string = 'NORMAL';
  quickIssueMode: boolean = false;
  jpegQuality: number = 95;
  exportTreeUri: string = '';
  projectSelectionCleared: boolean = false;
  /** Most recently selected capture projects, newest first. */
  recentProjectIds: number[] = [];
  browserSort: string = 'LAST_CAPTURE';
  browserAscending: boolean = false;
  /** Offline-variant-only gate for displaying manually entered project addresses. */
  offlineAddressVisible: boolean = false;
}
// Upgrade only the capture preset and the feature tour, independently of permissions.
export function restoreCapturePreferences(settings: Settings, old: Partial<Settings>): void {
  const selected = old.photoQuality;
  if (old.qualityVersion === settings.qualityVersion && selected !== undefined &&
    Number.isInteger(selected) && selected >= 0 && selected <= 4) {
    settings.photoQuality = selected;
  }
  settings.editQuality = settings.photoQuality === 4 ? 2 : settings.photoQuality;
  if (old.guideVersion === settings.guideVersion && old.guideDone !== undefined) {
    settings.guideDone = old.guideDone;
  }
}

export class AddressParts { province: string=''; city: string=''; district: string=''; detail: string=''; }
export class Fix {
  latitude: number = 0;
  longitude: number = 0;
  altitude: number | null = null;
  accuracy: number = 0;
  timestamp: number = 0;
  address: string = '';
  addressParts: AddressParts | null = null;
  /** HarmonyOS LocationSourceType value; -1 means the source was not reported. */
  sourceType: number = -1;
}
export class CaptureJobResult {
  item:MediaItem=new MediaItem();
  originalSaved:boolean=false;
}
export class Snapshot {
  presentationVersion: number = 2; // Missing in parsed v0.2.8 snapshots: retain legacy rendering.
  mirrorPreview:boolean=false;
  autoPhotoRatio:boolean=false;
  captureRatio: number = 0; // 0 preserves legacy/native framing; new photos freeze 3:4 or 4:3.
  albumCopy: boolean = false;
  albumOriginal: boolean = false;
  timestamp: number = Date.now();
  project: string = '';
  route: string = '';
  category: string = '';
  address: string = '';
  locationStatus: string = 'UNAVAILABLE';
  addressIsAutomatic: boolean = false;
  fix: Fix | null = null;
  watermark: Watermark = new Watermark();
  projectId: number = 0;
  mediaId: number = 0;
  captureTimestamp: number = 0;
}
/** Copy capture-time metadata only; callers updating an existing row retain its current project. */
export function hydrateMediaFromSnapshot(m: MediaItem,s: Snapshot): void {
  if(s.projectId>0)m.projectId=s.projectId;
  m.latitude=s.fix?s.fix.latitude:null;
  m.longitude=s.fix?s.fix.longitude:null;
  m.altitude=s.fix?s.fix.altitude:null;
  m.locationAccuracy=s.fix?s.fix.accuracy:null;
  m.locationTimestamp=s.fix?s.fix.timestamp:null;
  m.locationStatus=s.locationStatus||'UNAVAILABLE';
  m.addressText=s.address||(s.fix?s.fix.address:'')||'';
  m.createdAt=s.captureTimestamp||s.timestamp||m.timestamp;
}
export class Style {
  id: string; name: string; accent: string; background: string;
  constructor(id: string,name: string,accent: string,background: string) {
    this.id=id; this.name=name; this.accent=accent; this.background=background;
  }
}
export const STYLES: Style[] = [
  new Style('CLASSIC','经典工程水印','#FFB300','#17232C'),
  new Style('MINIMAL','极简水印','#FFFFFF','#263238'),
  new Style('INFO_BOARD','工程信息板','#FFB300','#263238'),
  new Style('ENGINEERING_BLUE','蓝白工程记录','#1976D2','#F1F7FF'),
  new Style('CONSTRUCTION_TABLE','施工表格','#456A86','#EDF3F7'),
  new Style('INSPECTION','巡检记录','#26A69A','#173A36'),
  new Style('ACCEPTANCE','验收记录','#214A72','#F3F7FB'),
  new Style('TIME_LOCATION','大字时间地点','#FFCC66','#17232C'),
  new Style('WHITEBOARD','白板框','#17212B','#FAFAF7')
];
export const QUALITY_NAMES: string[] = ['更小文件','标准省空间','较清晰','原尺寸高清'];
export const QUALITY_EDGES: number[] = [1280,1920,2560,0];
export const QUALITY_JPEG: number[] = [65,75,85,95];
export function pad(n: number): string { return n.toString().padStart(2,'0'); }
export function fontFamily(id:string=''):string{return id?'sitecam_'+id.replace(/[^a-zA-Z0-9]/g,'_'):'sans-serif';}
export function dateText(t: number): string { const d=new Date(t); return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`; }
export function timeText(t: number): string { const d=new Date(t); return `${dateText(t)} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`; }
export function timeMask(w:Watermark):number {
  return w.timeMask===undefined?(w.dateOnly===true?3:15):w.timeMask;
}
export function formatWatermarkTime(value:string,mask:number):string {
  if(mask===0)return '';
  if(mask===15)return value;
  const m=value.match(/^(\d{4})[.\/-](\d{2})[.\/-](\d{2})[ T](\d{2}):(\d{2}):(\d{2})$/);
  if(!m)return value;
  const date=[...(mask&1?[m[1]]:[]),...(mask&2?[m[2]+'.'+m[3]]:[])].join('.');
  const clock=mask&4?m[4]+':'+m[5]+(mask&8?':'+m[6]:''):(mask&8?m[6]+'秒':'');
  return [date,clock].filter(v=>v.length>0).join(' ');
}
export function watermarkTimeText(t: number): string { const d=new Date(t); return `${d.getFullYear()}.${pad(d.getMonth()+1)}.${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`; }
export function safeName(s: string): string {
  const cleaned=s.replace(/[\\/:*?"<>|\r\n]/g,'_').trim();
  if(cleaned.length<=100)return cleaned||'工程';
  // Keep a short trailing extension inside the 100-character budget: capture
  // callers append a timestamp and ".jpg", and the old slice could drop it.
  const dot=cleaned.lastIndexOf('.'),ext=dot>0?cleaned.slice(dot):'';
  const kept=ext.length>1&&ext.length<=12?cleaned.slice(0,100-ext.length)+ext:cleaned.slice(0,100);
  return kept||'工程';
}
export function exportZipName(projects:Project[], timestamp:number):string {
  if(!projects.length)throw new Error('请选择工程');
  const first=projects.slice().sort((a:Project,b:Project)=>a.id-b.id)[0];
  // Match Android's NamingEngine before applying the shared ZIP name format.
  const name = first.name.replace(/[\\/:*?"<>| \t\n\v\f\r+]/g, '_').replace(/^_+|_+$/g, '') || 'SiteCam';
  const prefix=Array.from(name).slice(0,54).join('');
  const suffix=projects.length>1?`等${projects.length}个工程`:'';
  return prefix+suffix+'_'+dateText(timestamp)+'.zip';
}
/** The same current-fix boundary is used by capture output and address availability. */
export function isCaptureFreshFix(fix: Fix|null, now: number = Date.now()): boolean {
  if(!fix||!Number.isFinite(now)||!Number.isFinite(fix.timestamp))return false;
  if(!Number.isFinite(fix.latitude)||!Number.isFinite(fix.longitude)||fix.latitude < -90||fix.latitude > 90||fix.longitude < -180||fix.longitude > 180)return false;
  const age=now-fix.timestamp;
  return age>=-30000&&age<=30000;
}
export function captureSnapshot(p: Project, settings: Settings, fix: Fix|null): Snapshot {
  const s=new Snapshot(); s.project=p.name;s.projectId=p.id;s.route=p.route;s.category=p.category || p.categoryName;
  s.captureTimestamp=s.timestamp;
  s.watermark=JSON.parse(JSON.stringify(settings.watermark)) as Watermark;
  const captureFresh=isCaptureFreshFix(fix,s.timestamp);
  const usable=!!fix&&(!OFFLINE_BUILD||(fix.sourceType===1&&captureFresh));
  if(usable&&fix) { s.fix=JSON.parse(JSON.stringify(fix)) as Fix; s.locationStatus=captureFresh?'FRESH':'STALE'; }
  if(OFFLINE_BUILD){
    s.address=p.address||'';
    for(const field of s.watermark.fields)if(field.key==='address'){field.enabled=settings.offlineAddressVisible;if(field.label==='现场位置')field.label='具体地址';}
  }else{
    if(fix&&!usable){s.fix=JSON.parse(JSON.stringify(fix)) as Fix;s.locationStatus='STALE';}
    s.address=p.address || (captureFresh ? (fix?.address || '定位不可用') : '定位不可用');
    s.addressIsAutomatic=!p.address&&captureFresh;
  }
  return s;
}

export function resetWatermarkFields(source: Watermark): Watermark {
  const out=JSON.parse(JSON.stringify(source)) as Watermark;
  const defaults=new Watermark().fields;
  const system: Field[]=[];
  const current=Array.isArray(out.fields)?out.fields:[];
  for(const d of defaults){const f=current.find((v:Field)=>v.key===d.key);if(f){f.label=d.label;system.push(f);}else{const missing=JSON.parse(JSON.stringify(d)) as Field;missing.enabled=d.key==='elevation'?false:d.enabled;system.push(missing);}}
  out.fields=system.concat(current.filter((f:Field)=>!defaults.some((d:Field)=>d.key===f.key)));
  return out;
}

/**
 * Load persisted settings without applying the editor's explicit "restore
 * defaults" action. User labels, values, enabled flags, custom fields and
 * their order are part of the saved document and must survive reopening.
 * Deliberately reordered, customized, and partial field lists are left intact;
 * only the newly introduced opt-in field is inserted when it is absent.
 */
export function migrateWatermarkFields(source: Watermark): Watermark {
  const out=JSON.parse(JSON.stringify(source)) as Watermark;
  if(out.widthRatio===undefined)out.widthRatio=.6;
  const defaults=new Watermark().fields;
  if(!Array.isArray(out.fields)) {out.fields=JSON.parse(JSON.stringify(defaults)) as Field[];for(const f of out.fields)if(f.key==='elevation')f.enabled=false;return out;}
  const fields=out.fields as Field[];
  // Older serialized fields did not always include the enabled flag. Restore
  // the historical enabled default while leaving every present user value,
  // label, and relative position untouched.
  for(const f of fields){if((f.enabled as boolean)===undefined)f.enabled=f.key==='elevation'?false:true;}
  if(!fields.some((f:Field)=>f.key==='weather'))fields.push(new Field('weather','天气'));
  if(fields.some((f:Field)=>f.key==='elevation'))return out;
  const elevation=new Field('elevation','海拔');
  elevation.enabled=false;
  const address=fields.find((f:Field)=>f.key==='address');
  if(address)fields.splice(fields.indexOf(address)+1,0,elevation);else fields.push(elevation);
  return out;
}
