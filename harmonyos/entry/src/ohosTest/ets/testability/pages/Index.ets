import { enableOpticalStabilization } from '../../../../main/ets/core/CameraEnhancement';
import { CaptureOrientationChecks } from '../CaptureOrientationChecks';
import { missingVideoCodec } from '../VideoEnvironment';
import { RedBlueRepairChecks } from '../RedBlueRepairChecks';
import { Issue56Checks } from '../Issue56Checks';
import { ordinaryPhoneGrip } from '../../../../main/ets/core/DeviceLayoutProfile';
import { screenFamily,largeScreenScheme,smallCoverScreen,compactPhonePortrait } from '../../../../main/ets/core/DeviceLayoutProfile';
import { FoldCoverControls } from '../../../../main/ets/pages/components/FoldCoverControls';
import { WatermarkWidthChecks } from '../WatermarkWidthChecks';
import { CoreRepairChecks } from '../CoreRepairChecks';
import { WatermarkUpgradeChecks } from '../WatermarkUpgradeChecks';
import { checkVideoFrames } from '../VideoOutputChecks';
import { cameraLayout, captureDegrees, windowOrientationTarget, usesInnerScreen, rightCameraDock } from '../../../../main/ets/core/CameraLayout';
import { util } from '@kit.ArkTS';
import zlib from '@ohos.zlib';
import { ExportService, ExportReport } from '../../../../main/ets/core/ExportService';
import { common } from '@kit.AbilityKit';
import { image } from '@kit.ImageKit';
import { fileIo as fs } from '@kit.CoreFileKit';
import { LengthMetricsUnit } from '@kit.ArkUI';
import nativeVideo from 'libsitecam.so';
import { Store } from '../../../../main/ets/core/Store';
import { Project, MediaItem, Snapshot, Settings, WatermarkTemplate, Fix, STYLES, captureSnapshot } from '../../../../main/ets/core/Models';
import { MediaService, EditRecipe, EditStep, Mark } from '../../../../main/ets/core/MediaService';
import { layoutWatermark, resolveFields, watermarkPixelMap } from '../../../../main/ets/core/WatermarkRenderer';
import { DataParityChecks } from '../DataParityChecks';
import { DateRangeDialogChecks } from '../DateRangeDialogChecks';
import { Review031DataChecks } from '../Review031DataChecks';
import { LocationServiceChecks } from '../LocationServiceChecks';
import { PermissionGuideChecks } from '../PermissionGuideChecks';
import { AddressRefreshPlacementChecks } from '../AddressRefreshPlacementChecks';
import { ProjectPanelGeometryChecks } from '../ProjectPanelGeometryChecks';
import { CameraLensCapability, buildReferenceZoomPresets, buildSessionZoomPresets, buildZoomPresets, isNearestZoomPreset, isValidZoomRatio, lensRoleForCameraType, lensRoleFromPublicFacts, matchedLogicalLensZoomPresets, nativeLensForZoom, nearbyZoomPointFocalLength, referenceZoomFactor, referenceZoomFromSession, sessionZoomFromReference, zoomPresetLabel, zoomPresetsWithLensEvidence } from '../../../../main/ets/core/CameraCapability';
class Result {name: string='';pass: boolean=false;skipped: boolean=false;message: string='';}
function gpsDms(value: string): number { const p=value.split(',').map((v:string)=>Number(v.trim())); if(p.length!==3||p.some((v:number)=>!Number.isFinite(v)))throw new Error('GPS EXIF不是DMS格式'); return p[0]+p[1]/60+p[2]/3600; }
@Entry @Component
struct Verification {
 @State results: Result[]=[];
 @State finished: boolean=false;
 @State coverDemo: boolean=false;
 @State coverSize: number=0;
 @State coverTaps: number=0;
 private coverSizes: number[][]=[[96,96],[120,180],[180,120],[327,327],[320,240]];
 private sample: MediaItem=new MediaItem();
 private sampleProject: Project=new Project();
 private ctx: common.UIAbilityContext=getContext(this) as common.UIAbilityContext;
 private record(r:Result):void{this.results=this.results.concat(r);if(this.finished){const report=fs.openSync(this.ctx.filesDir+'/verification.json',fs.OpenMode.CREATE|fs.OpenMode.READ_WRITE|fs.OpenMode.TRUNC);fs.writeSync(report.fd,JSON.stringify(this.results,null,2));fs.closeSync(report);}console.info('SITECAM_TEST '+JSON.stringify(r));}
 private async check(name: string,run: ()=>Promise<void>): Promise<void>{const r=new Result();r.name=name;try{await run();r.pass=true;}catch(e){r.message=(e as Error).message;}this.record(r);}
 private async checkVideo(name: string,run: ()=>Promise<void>): Promise<void>{const r=new Result();r.name=name;try{await run();r.pass=true;}catch(e){const message=(e as Error).message;if(missingVideoCodec(message)){r.pass=true;r.skipped=true;r.message='SKIP: '+message;}else{r.message=message;}}this.record(r);}
 private assert(value: boolean,message: string): void {if(!value)throw new Error(message);}
 async aboutToAppear(): Promise<void> {if(AppStorage.get<boolean>('captureOrientationOnly')){const result=await CaptureOrientationChecks.run(this.ctx);const report=fs.openSync(this.ctx.filesDir+'/capture-orientation-verification.json',fs.OpenMode.CREATE|fs.OpenMode.READ_WRITE|fs.OpenMode.TRUNC);try{fs.writeSync(report.fd,JSON.stringify(result,null,2));}finally{fs.closeSync(report);}this.finished=true;return;}if(AppStorage.get<boolean>('watermarkWidthOnly')){for(const style of STYLES)await this.check('内容宽度与字段边界 '+style.id,async()=>WatermarkWidthChecks.forStyle(style.id));const report=fs.openSync(this.ctx.filesDir+'/watermark-width-verification.json',fs.OpenMode.CREATE|fs.OpenMode.READ_WRITE|fs.OpenMode.TRUNC);fs.writeSync(report.fd,JSON.stringify(this.results,null,2));fs.closeSync(report);this.finished=true;return;}console.info('SITECAM_FOLDERCAP '+canIUse('SystemCapability.FileManagement.UserFileService.FolderSelection'));const files=new MediaService(this.ctx);const project=new Project();project.name='鸿蒙验收工程';project.address='这是用于验证长地址自动换行的完整现场位置，北段雨水管施工现场三号检查井旁，最后一行必须完整显示';const settings=new Settings();const snap=captureSnapshot(project,settings,null);
  await this.check('红蓝审查回归：记录/实际握持/视频分类',async()=>RedBlueRepairChecks.run());
  await this.check('损坏未知记录拒绝后JSON与成品保留',async()=>RedBlueRepairChecks.damagedRecordPreserved(this.ctx));
  await this.check('历史超长镜像文字基线兼容',async()=>RedBlueRepairChecks.nativeTextHistory());
  await this.check('文字重开命中与变换顺序',async()=>Issue56Checks.annotations());
  await this.check('0.2.10标签排序与旧快照',async()=>WatermarkUpgradeChecks.presentation(this.ctx));
  await this.check('设置保存顺序与重开恢复',async()=>CoreRepairChecks.settingsOrderAndReopen(this.ctx));
  await this.check('视频快照元数据与旧手工地址',async()=>CoreRepairChecks.videoMetadataAndLegacyAddress(this.ctx));
  await this.check('删除失败回滚与中断恢复',async()=>CoreRepairChecks.deletionRollbackAndRecovery(this.ctx));
  await this.check('0.2.10恢复默认保留内容',async()=>WatermarkUpgradeChecks.reset());
  await this.check('0.2.10当前模板同步持久化',async()=>WatermarkUpgradeChecks.reopen(this.ctx));
  await this.check('定位新鲜度及快照隔离',async()=>{const f=new Fix();f.timestamp=Date.now()-600000;const s=captureSnapshot(project,settings,f);this.assert(s.locationStatus==='STALE','旧定位被当作实时定位');settings.watermark.style='INFO_BOARD';this.assert(s.watermark.style==='CLASSIC','快照受后续设置影响');this.assert(resolveFields(s).some(v=>v.value.includes('旧定位')),'未显示旧定位标识');});
  await this.check('核心数据字段与事务对齐',async()=>{const db=new Store('parity_'+Date.now());await db.open(this.ctx);try{await DataParityChecks.check(db);}finally{await db.close();}}); await this.check('拍照声音默认开启且关闭后保留',async()=>{await DataParityChecks.shutterSoundFixture(this.ctx);}); await this.check('设置与模板重开持久化',async()=>{await DataParityChecks.templateReopenFixture(this.ctx);}); await this.check('旧v2数据库升级保留',async()=>{await DataParityChecks.upgradeFixture(this.ctx);}); await this.check('导出交付失败完整报告',async()=>{await DataParityChecks.exportDeliveryFixture(this.ctx);}); await this.check('压缩导出EXIF保留',async()=>{await DataParityChecks.exportExifFixture(this.ctx);});
  await this.check('移动媒体并发处理保留最新资料',async()=>Review031DataChecks.preservesMovedMediaAndNewIssue(this.ctx));
  await this.check('删除媒体拒绝迟到写入',async()=>Review031DataChecks.deletedTargetsAreRejected(this.ctx));
  await this.check('地址刷新定位与地址边界',async()=>LocationServiceChecks.check());
  await this.check('地址刷新无缓存及撤权收尾',async()=>LocationServiceChecks.serviceBoundaries());
  await this.check('权限引导未申请时不跳系统设置',async()=>{PermissionGuideChecks.check();});
  await this.check('地址刷新按钮避让水印边界',async()=>AddressRefreshPlacementChecks.check());
  await this.check('工程切换面板窗口边界',async()=>ProjectPanelGeometryChecks.check());
  await this.check('当前窗口容量不依赖机型',async()=>{
    for(const name of ['Pocket 2','Pura X','Pura X View','']){this.assert(screenFamily(name,true,1,2,390,720)==='REGULAR','机型影响窄窗布局');this.assert(screenFamily(name,false,0,0,900,600)==='WIDE','宽窗容量未启用');}
    this.assert(!largeScreenScheme('REGULAR',false,0,'tablet'),'平板窄窗误用双栏');
    this.assert(smallCoverScreen(screenFamily('',false,0,0,180,180),false,0),'小窗口容量未识别');
  });
  await this.check('竖屏倍率依当前窗口',async()=>{
    for(const kind of ['phone','tablet'])for(const foldable of [true,false]){this.assert(compactPhonePortrait('REGULAR',foldable,kind,390,720),'竖窗倍率未收敛');this.assert(!compactPhonePortrait('WIDE',foldable,kind,720,390),'横窗误用竖窗倍率');}
  });
  await this.check('光学防抖能力探测与回退',async()=>{
    let probes=0,applies=0;
    this.assert(!enableOpticalStabilization(23,()=>{probes++;return true;},()=>{applies++;})&&probes===0&&applies===0,'旧系统不应访问 OIS');
    this.assert(!enableOpticalStabilization(24,()=>false,()=>{applies++;})&&applies===0,'不支持时不应设置 OIS');
    this.assert(enableOpticalStabilization(24,()=>true,()=>{applies++;})&&applies===1,'支持时未启用 OIS');
    this.assert(!enableOpticalStabilization(24,()=>{throw new Error('unavailable');},()=>{})&&!enableOpticalStabilization(24,()=>true,()=>{throw new Error('failed');}),'能力查询或设置失败未回退');
  });
  await this.check('公开镜头能力与动态倍率入口',async()=>{
    const presets=buildZoomPresets(.54,5,[.54,1,3.2]);
    this.assert(presets.includes(.54)&&presets.includes(1)&&presets.includes(3.2)&&!presets.includes(2),'原生倍率遗漏或加入了固定数字倍率');
    this.assert(presets.length===3&&!presets.includes(.5),'未公开倍率被误当快捷物理镜头');
    this.assert(buildZoomPresets(.54,5,[]).length===0,'单靠数字范围伪造了镜头入口');
    this.assert(buildSessionZoomPresets(.54,10,1).join(',')==='0.54,1','会话兜底倍率应克制为超广角下限与主摄基准');
    this.assert(buildSessionZoomPresets(1,10).join(',')==='1'&&buildSessionZoomPresets(1,1).join(',')==='1','无超广角时不应凭空补出数码倍率');
    this.assert(zoomPresetsWithLensEvidence([.54,1,2,3,5,10],[1,5]).join(',')==='0.54,1,5','无真实镜头证据的数码倍率泄漏到了快捷入口');
    const logicalTele=new CameraLensCapability();logicalTele.logical=true;logicalTele.constituentEquivalentFocalLengths=[13,24,120];
    this.assert(matchedLogicalLensZoomPresets(logicalTele,.54,10,1,[.54,1,2,3,5,10],[13,24,48,72,120,240]).join(',')==='0.54,1,5','逻辑多摄未按真实成员焦距匹配原生倍率');
    this.assert(isNearestZoomPreset(.54,.54,presets)&&!isNearestZoomPreset(.54,.6,presets),'倍率选中态重叠');
    this.assert(lensRoleForCameraType(2)==='ULTRA_WIDE'&&lensRoleForCameraType(3)==='TELEPHOTO','公开相机类型未识别');
    this.assert(lensRoleFromPublicFacts(0,[13])==='ULTRA_WIDE'&&lensRoleFromPublicFacts(0,[77])==='TELEPHOTO'&&lensRoleFromPublicFacts(0,[])==='UNKNOWN'&&lensRoleFromPublicFacts(0,[13,25])==='UNKNOWN','未公开物理焦距被误判为镜头角色');
    this.assert(nearbyZoomPointFocalLength(1,[5.5,2],[137,50])===0&&nearbyZoomPointFocalLength(2,[5.5,2],[137,50])===50&&nearbyZoomPointFocalLength(2.03,[5.5,2],[137,50])===50,'远距zoomPoint被误当作当前焦段');
    this.assert(zoomPresetLabel(.54)==='0.54×'&&zoomPresetLabel(1)==='1×','倍率标签格式错误');
    const teleFactor=referenceZoomFactor(24,76.8);
    this.assert(teleFactor===3.2&&sessionZoomFromReference(3.2,teleFactor,1,10)===1&&referenceZoomFromSession(1,teleFactor)===3.2,'独立镜头主摄参考倍率映射错误');
    this.assert(sessionZoomFromReference(1,teleFactor,1,10)===1&&referenceZoomFromSession(10,teleFactor)===32,'参考倍率钳制或反向映射错误');
    const telePresets=buildReferenceZoomPresets(1,5,teleFactor,[],true);
    this.assert(telePresets.includes(3.2)&&telePresets.filter((value:number)=>value===3.2).length===1&&!telePresets.includes(1),'独立长焦仍显示会话1倍或重复入口');
    const onePresets=buildZoomPresets(1,10,[1,1]);
    this.assert(onePresets.filter((value:number)=>value===1).length===1,'最小倍率为1时产生重复入口');
    this.assert(isValidZoomRatio(.54,.54,10)&&!isValidZoomRatio(7400103,1,10)&&!isValidZoomRatio(11,.54,10),'倍率读回未拒绝错误码或越界值');
    const lenses:CameraLensCapability[]=[];
    for(const factor of [.54,1,3.2]){const lens=new CameraLensCapability();lens.cameraPosition=1;lens.referenceZoomMapped=true;lens.referenceZoomFactor=factor;lens.photoOutputCandidate=true;lens.videoOutputCandidate=true;lenses.push(lens);}
    this.assert(nativeLensForZoom(lenses,1,3.2,false)===2&&nativeLensForZoom(lenses,2,1.8,false)===1&&nativeLensForZoom(lenses,1,.7,false)===0,'全局倍率未切换到可调用的原生镜头');
    lenses[2].videoOutputCandidate=false;
    this.assert(nativeLensForZoom(lenses,1,3.2,true)===1,'录像模式选中了无录像输出的镜头');
    lenses[0].cameraPosition=2;
    this.assert(nativeLensForZoom(lenses,1,.7,false)===1,'变焦切到了另一朝向');
    lenses[1].logical=true;
    this.assert(nativeLensForZoom(lenses,1,3.2,false)===2,'逻辑会话没有切到公开可绑定的原生长焦');
    lenses[2].appAccessible=false;
    this.assert(nativeLensForZoom(lenses,1,3.2,false)===1,'无法绑定的逻辑成员被当作可调用镜头');
  });
  await this.check('小外屏与上下悬停按钮边界',async()=>{for(const size of this.coverSizes){const l=cameraLayout(size[0],size[1],3/4,false,-1,0,true);this.assert(l.side&&!l.hover&&l.toolbarHeight===0,'小外屏未使用右侧简化栏');this.assert(l.controlsWidth>=44&&l.controlsHeight===size[1]&&l.controlsX+l.controlsWidth===size[0]&&l.previewX+l.previewWidth<=l.controlsX+.1,'外屏控件越界或遮挡取景');}const h=cameraLayout(364,861,3/4,true,425,10);this.assert(h.hover&&h.previewY+h.previewHeight<425&&h.controlsY>=435,'小折叠悬停未避让折痕');});
  await this.check('折叠内外屏与三折状态识别',async()=>{this.assert(!usesInnerScreen(false,1)&&!usesInnerScreen(true,0)&&!usesInnerScreen(true,2),'直屏或外屏误用大屏方案');for(const status of [1,3,11,12,13,21,22,23])this.assert(usesInnerScreen(true,status),'内屏状态遗漏 '+status);});
  await this.check('方屏与一物理像素临界方向',async()=>{for(const density of [1,2,3,3.5]){this.assert(rightCameraDock(600,600,density)&&rightCameraDock(600,600+1/density,density),'方屏或一像素边界未靠右');this.assert(!rightCameraDock(600,600+2/density,density),'竖屏误用右栏');const l=cameraLayout(600,600,3/4,false,-1,0,false,density);this.assert(l.side&&l.controlsY===l.toolbarHeight&&l.controlsHeight===600-l.toolbarHeight,'方屏快门区域不居中');}});
  await this.check('横屏与Android三区规划一致',async()=>{for(const size of [[800,360],[900,450],[1107,720],[1280,800],[711,799],[840,1200],[800,800],[360,800]]){const landscape=size[0]>=size[1];const l=cameraLayout(size[0],size[1],landscape?4/3:3/4);this.assert(l.side===landscape,'横屏误判 '+size);if(landscape){this.assert(l.toolbarWidth>=l.previewWidth&&l.toolbarHeight<=104,'顶部工具未贴取景');this.assert(l.previewX>=0&&l.controlsY===l.toolbarHeight,'横屏控件位置错误');this.assert(l.controlsX>=l.previewX+l.previewWidth-1&&l.controlsWidth>=148,'取景与右侧拍摄区相交');this.assert(Math.abs(l.previewWidth/l.previewHeight-4/3)<.001,'横屏取景比例错误');}}});
  await this.check('已确认平板横屏无顶栏整行和手机握持留白',async()=>{for(const fontScale of [1,1.5,2]){const l=cameraLayout(1280,800,4/3,false,-1,0,false,2,[],fontScale,false,0,true);this.assert(l.immersivePhoneLandscape&&l.toolbarWidth===56&&l.toolbarHeight===800&&l.controlsY===0,'平板未采用确认图的左工具和右侧同轴栏');this.assert(Math.abs(l.controlsX-l.previewX-l.previewWidth)<.001&&Math.abs(l.controlsX+l.controlsWidth-1280)<.001&&l.previewY<32,'平板出现额外握持空白或顶部整行');}});
  await this.check('普通长条手机握持留白',async()=>{
    this.assert(ordinaryPhoneGrip(false,'phone',390,844)&&ordinaryPhoneGrip(false,'phone',844,390),'普通长条手机握持条件缺失');
    this.assert(!ordinaryPhoneGrip(true,'phone',390,844)&&!ordinaryPhoneGrip(false,'tablet',390,844)&&!ordinaryPhoneGrip(false,'phone',600,700),'平板折叠或方窗误套手机握持留白');
    const phone=cameraLayout(390,844,3/4,false,-1,0,false,1,[],1,true),regular=cameraLayout(390,844,3/4);
    this.assert(phone.controlsHeight>=44+44+82+8+72&&phone.controlsHeight-regular.controlsHeight>=64,'普通手机自然内容与底部握持区未完整保留');
    const large=cameraLayout(390,844,3/4,false,-1,0,false,1,[],2,true,310);
    this.assert(large.controlsHeight>=310&&large.controlsY+large.controlsHeight===844,'大字自然控件高度挤掉握持留白');
    this.assert(Math.abs(large.previewWidth/large.previewHeight-3/4)<.001&&large.previewY+large.previewHeight<=large.controlsY+.1,'大字预算改变取景比例或遮挡拍摄区');
    const tablet=cameraLayout(840,1200,3/4,false,-1,0,false,1,[],2,false,310);
    this.assert(tablet.controlsHeight===cameraLayout(840,1200,3/4).controlsHeight,'平板误套手机自然内容握持预算');
    const horizontal=cameraLayout(844,390,4/3,false,-1,0,false,1,[],1,true,0,true);
    this.assert(horizontal.controlsX+horizontal.controlsWidth<=844-48&&horizontal.immersivePhoneLandscape,'普通横屏握持区或已采用沉浸结构缺失');
    this.assert(Math.abs(horizontal.previewWidth/horizontal.previewHeight-4/3)<.001,'增加握持区改变了取景比例');
  });
  await this.check('手机横屏与悬停布局边界',async()=>{for(const size of [[360,800],[412,915],[599,800],[600,800],[839,800],[840,800],[1280,800],[360,400]]){for(const ratio of [3/4,4/3]){const l=cameraLayout(size[0],size[1],ratio);this.assert(l.previewX>=0&&l.previewY>=0&&l.previewX+l.previewWidth<=size[0]+1&&l.previewY+l.previewHeight<=size[1]+1,'取景超出窗口');this.assert(Math.abs(l.previewWidth/l.previewHeight-ratio)<.001,'取景拉伸');this.assert(l.controlsX+l.controlsWidth<=size[0]+1&&l.controlsY+l.controlsHeight<=size[1]+1,'按钮超出窗口');}}const h=cameraLayout(800,1000,4/3,true,490,20);this.assert(h.hover&&h.previewY+h.previewHeight<=484&&h.controlsY>=540,'悬停折痕避让失败');const invalid=cameraLayout(360,800,3/4,true,-1,0);this.assert(!invalid.hover,'未知折痕不应启用悬停');});
  await this.check('三向拍摄及倒置保持',async()=>{this.assert(captureDegrees('AUTO',180,90)===90&&captureDegrees('AUTO',180,270)===270,'倒置翻转');this.assert(captureDegrees('LEFT',0,0)===90&&captureDegrees('RIGHT',0,0)===270&&captureDegrees('PORTRAIT',90,90)===0,'固定方向错误');this.assert(windowOrientationTarget('AUTO',true)==='LOCKED','自动拍摄未冻结当前UI方向');this.assert(windowOrientationTarget('AUTO',false)==='AUTO_ROTATION_RESTRICTED','自动方向恢复未沿用原策略');this.assert(windowOrientationTarget('PORTRAIT',true)==='PORTRAIT'&&windowOrientationTarget('LEFT',true)==='LANDSCAPE'&&windowOrientationTarget('RIGHT',true)==='LANDSCAPE_INVERTED','固定方向映射错误');});
  await this.check('日期筛选规则',async()=>{DateRangeDialogChecks.check();});
  for(const style of STYLES){await this.check('水印完整布局 '+style.id,async()=>{snap.watermark.style=style.id;const canvas=new OffscreenCanvas(1080,1440,LengthMetricsUnit.PX);const ctx=canvas.getContext('2d');const layout=layoutWatermark(ctx,1080,1440,snap);this.assert(layout.x>=0&&layout.y>=0&&layout.x+layout.w<=1080&&layout.y+layout.h<=1440,'卡片超出照片');for(const l of layout.lines){this.assert(l.x>=layout.x-1&&l.y-l.ascent>=layout.y-1,'文字顶部/左侧超出卡片');this.assert(l.x+l.width<=layout.x+layout.w+1,'文字右侧超出卡片');this.assert(l.y+l.descent<=layout.y+layout.h+1,'文字末行被裁切');}const pm=watermarkPixelMap(1080,1440,snap);try{const pack=image.createImagePacker();try{await files.write(this.ctx.filesDir+'/test_'+style.id+'.png',await pack.packing(pm,{format:'image/png',quality:100}));}finally{await pack.release();}}finally{await pm.release();}});}
  await this.check('水印横竖屏大字号与长地址边界',async()=>{const longSnap=JSON.parse(JSON.stringify(snap)) as Snapshot;longSnap.address='这是用于验证折叠屏窄窗口和横竖屏布局的超长现场位置，北段雨水管施工现场三号检查井旁，最后一行必须完整显示且不能越过卡片边界';for(const style of STYLES)for(const scale of [.6,2])for(const size of [[1080,1440],[1440,1080],[480,800]]){longSnap.watermark.style=style.id;longSnap.watermark.fontScale=scale;const canvas=new OffscreenCanvas(size[0],size[1],LengthMetricsUnit.PX);const layout=layoutWatermark(canvas.getContext('2d'),size[0],size[1],longSnap);this.assert(layout.x>=0&&layout.y>=0&&layout.x+layout.w<=size[0]&&layout.y+layout.h<=size[1],style.id+'卡片边界失败');for(const l of layout.lines)this.assert(l.x>=layout.x-1&&l.x+l.width<=layout.x+layout.w+1&&l.y-l.ascent>=layout.y-1&&l.y+l.descent<=layout.y+layout.h+1,style.id+'文字边界失败');}});
  const pixels=new Uint8Array(3000*2000*4);for(let yy=0;yy<2000;yy++)for(let xx=0;xx<3000;xx++){const i=(yy*3000+xx)*4;pixels[i]=20+xx%80;pixels[i+1]=30+yy%80;pixels[i+2]=160;pixels[i+3]=255;}const base=await image.createPixelMap(pixels.buffer,{editable:true,pixelFormat:image.PixelMapFormat.RGBA_8888,size:{width:3000,height:2000}});const pack=image.createImagePacker();const bytes=await pack.packing(base,{format:'image/jpeg',quality:95});await pack.release();await base.release();
  await this.check('手机取景比例与双存照片中心裁剪',async()=>{
    for(const ratio of [3/4,4/3]){
      const shot=JSON.parse(JSON.stringify(snap)) as Snapshot;
      shot.captureRatio=ratio;
      const originalPath=this.ctx.cacheDir+'/framed_original_'+Date.now()+'.jpg';
      try{
        const capture=await files.capture(bytes.slice(0),shot,1,0,originalPath);
        const m=capture.item;
        this.assert(capture.originalSaved,'无水印照片未保存');
        this.assert(Math.abs(m.width/m.height-ratio)<.002,'保存画幅不同于取景');
        this.assert(Math.max(m.width,m.height)===1920,'保存未按所选画质缩放');
        const source=image.createImageSource(m.path);
        try{
          const original=image.createImageSource(originalPath);
          try{
            const info=await original.getImageInfo();
            this.assert(info.size.width===m.width&&info.size.height===m.height,'双存照片尺寸不一致');
            const date=await source.getImageProperty(image.PropertyKey.DATE_TIME_ORIGINAL);
            this.assert(!!date&&date===await original.getImageProperty(image.PropertyKey.DATE_TIME_ORIGINAL),'双存照片拍摄时间不一致');
          }finally{await original.release();}
        }finally{await source.release();}
      }finally{await files.removePath(originalPath);}
    }
  });
  await this.check('冻结快照定位零值负值与原件元数据',async()=>{const geo=JSON.parse(JSON.stringify(snap)) as Snapshot;const fix=new Fix();fix.latitude=0;fix.longitude=-122.4194;fix.altitude=-3;fix.accuracy=4.5;fix.timestamp=geo.timestamp;fix.address='负经度测试地址';geo.fix=fix;geo.address=fix.address;geo.locationStatus='FRESH';const m=(await files.capture(bytes.slice(0),geo,0,0,'')).item;const saved=JSON.parse(m.snapshot) as Snapshot;this.assert(m.projectId===geo.projectId&&m.latitude===0&&m.longitude===-122.4194&&m.altitude===-3&&m.locationAccuracy===4.5&&m.locationTimestamp===fix.timestamp,'MediaItem定位字段未跟随冻结快照');this.assert(saved.fix!==null&&saved.fix.latitude===0&&saved.fix.longitude===-122.4194&&saved.address===geo.address,'原件snapshot定位漂移');const src=image.createImageSource(m.path);try{const lat=await src.getImageProperty(image.PropertyKey.GPS_LATITUDE);const lon=await src.getImageProperty(image.PropertyKey.GPS_LONGITUDE);const latRef=await src.getImageProperty(image.PropertyKey.GPS_LATITUDE_REF);const lonRef=await src.getImageProperty(image.PropertyKey.GPS_LONGITUDE_REF);this.assert(Math.abs(gpsDms(lat)-0)<.0002&&Math.abs(gpsDms(lon)-122.4194)<.0002&&latRef==='N'&&lonRef==='W','GPS EXIF DMS与冻结定位不一致');}finally{await src.release();}});
  for(let q=0;q<4;q++){await this.check('照片编码、方向和 EXIF '+q,async()=>{const m=(await files.capture(bytes.slice(0),snap,q,90,'')).item;if(q===1)this.sample=m;const src=image.createImageSource(m.path);try{const info=await src.getImageInfo();this.assert(info.size.height===[1280,1920,2560,3000][q]&&info.size.width<info.size.height,'方向或尺寸错误');const date=await src.getImageProperty(image.PropertyKey.DATE_TIME_ORIGINAL);this.assert(!!date,'缺少快门时间 EXIF');}finally{await src.release();}});}
  await this.check('编辑成品独立保存',async()=>{const m=(await files.capture(bytes.slice(0),snap,1,0,'')).item;const r=new EditRecipe();r.rotation=90;r.flipX=true;const mark=new Mark();r.marks.push(mark);const out=await files.edit(m,r,1);this.assert(out!==m.path&&fs.accessSync(m.path)&&fs.accessSync(out),'编辑覆盖了原件');});
  snap.watermark.style='ENGINEERING_BLUE';for(const kind of ['arrow','rect','circle','freehand','text','mosaic']){await this.check('编辑工具落图 '+kind,async()=>{const m=(await files.capture(bytes.slice(0),snap,1,0,'')).item;const r=new EditRecipe();const step=new EditStep(kind);step.mark.kind=kind;step.mark.x=.12;step.mark.y=.18;step.mark.endX=.7;step.mark.endY=.72;step.mark.text='标注';step.mark.points=[.12,.18,.35,.35,.55,.22,.7,.72];r.steps.push(step);const out=await files.edit(m,r,1);const src=image.createImageSource(out);let pm:image.PixelMap|null=null;let baselinePath='';let baselineSource:image.ImageSource|null=null;let baseline:image.PixelMap|null=null;try{pm=await src.createPixelMap({editable:false});const info:image.ImageInfo=await pm.getImageInfo();const raw=new ArrayBuffer(pm.getPixelBytesNumber());await pm.readPixelsToBuffer(raw);const px=new Uint8Array(raw);let yellow=0;for(let i=0;i+3<px.length;i+=4)if(px[i]>130&&px[i+1]>80&&px[i+2]<130)yellow++;if(kind==='mosaic'){// Compare two identical JPEG edit pipelines so re-encoding noise does not look like a mark.
        const baselineItem=new MediaItem();baselineItem.id=m.id;baselineItem.name=m.name;baselineItem.type=m.type;baselineItem.path=m.path;baselineItem.snapshot=m.snapshot;baselineItem.timestamp=m.timestamp+1;
        baselinePath=await files.edit(baselineItem,new EditRecipe(),1);baselineSource=image.createImageSource(baselinePath);baseline=await baselineSource.createPixelMap({editable:false});const oldRaw=new ArrayBuffer(baseline.getPixelBytesNumber());await baseline.readPixelsToBuffer(oldRaw);const oldPx=new Uint8Array(oldRaw);const oi=info.size.width;let local=0,far=0;for(let yy=0;yy<info.size.height;yy+=8)for(let xx=0;xx<oi;xx+=8){const at=(yy*oi+xx)*4;const diff=Math.abs(px[at]-oldPx[at])+Math.abs(px[at+1]-oldPx[at+1])+Math.abs(px[at+2]-oldPx[at+2]);if(xx>oi*.1&&xx<oi*.75&&yy>info.size.height*.1&&yy<info.size.height*.8){if(diff>12)local++;}else if(diff>12)far++;}this.assert(local>10&&far<local/3,'马赛克未沿轨迹改变局部像素');
      }else this.assert(yellow>20,'工具未在成品落图');}finally{await baseline?.release();await baselineSource?.release();if(baselinePath)await files.removePath(baselinePath);await pm?.release();await src.release();}});}
  await this.check('数据库事务与升级保留',async()=>{const namespace='verification_'+Date.now();const db=new Store(namespace);await db.open(this.ctx);const p1=new Project();p1.name='事务A';const p2=new Project();p2.name='事务B';await db.putProject(p1);await db.putProject(p2);const m=new MediaItem();m.projectId=p1.id;m.issueTitle='管道接口';m.issueStatus='IN_PROGRESS';await db.putMedia(m);await db.moveMedia([m.id],p2.id);const list=await db.media();this.assert(list[0].projectId===p2.id&&list[0].issueStatus==='IN_PROGRESS','问题与媒体移动不一致');p2.locked=true;await db.putProject(p2);this.assert((await db.projects()).some(p=>p.locked),'工程锁定未保存');await db.close();const reopened=new Store(namespace);await reopened.open(this.ctx);this.assert((await reopened.media())[0].issueStatus==='IN_PROGRESS','重新打开后资料丢失');await reopened.close();});
  await this.check('模板设置和中断任务恢复',async()=>{const name='recovery_'+Date.now();const db=new Store(name);await db.open(this.ctx);const t=new WatermarkTemplate();t.name='复核模板';t.config=JSON.stringify(settings.watermark);await db.putTemplate(t);db.settings.templateId=t.id;await db.saveSettings();const m=new MediaItem();m.status='PROCESSING';m.source='/original.mp4';await db.putMedia(m);await db.close();const reopened=new Store(name);await reopened.open(this.ctx);this.assert(reopened.settings.templateId===t.id&&(await reopened.templates()).some(v=>v.name==='复核模板'),'模板或设置未保留');const recovered=(await reopened.media())[0];this.assert(recovered.status==='FAILED'&&recovered.source==='/original.mp4','中断任务错误标记完成或丢失原片路径');await reopened.close();});
  await this.check('连续裁剪及标注后旋转',async()=>{const m=(await files.capture(bytes.slice(0),snap,0,0,'')).item;const r=new EditRecipe();const annotation=new EditStep('arrow');annotation.mark.x=.2;annotation.mark.y=.2;annotation.mark.endX=.6;annotation.mark.endY=.6;r.steps.push(annotation);r.steps.push(new EditStep('rotate'));const crop=new EditStep('crop');crop.mark.x=0;crop.mark.y=0;crop.mark.endX=.5;crop.mark.endY=.5;r.steps.push(crop);r.steps.push(crop);const output=await files.edit(m,r,3);const src=image.createImageSource(output);try{const info=await src.getImageInfo();this.assert(Math.abs(info.size.width-m.height/4)<=2&&Math.abs(info.size.height-m.width/4)<=2,'连续裁剪顺序错误');}finally{await src.release();}});
  await this.check('工程导出实际文件与缺失报告',async()=>{const m=(await files.capture(bytes.slice(0),snap,1,0,'')).item;project.id=47;m.id=1;m.projectId=47;const missing=new MediaItem();missing.id=2;missing.projectId=47;missing.name='missing.jpg';missing.path=this.ctx.filesDir+'/does-not-exist.jpg';const stage=this.ctx.filesDir+'/export_test_'+Date.now();await fs.mkdir(stage);const exporter=new ExportService(this.ctx,files);await exporter.stage([project],[m,missing],stage,-1,()=>{});const dir=stage+'/鸿蒙验收工程_p47';const report=JSON.parse(fs.readTextSync(dir+'/export_report.json')) as ExportReport;this.assert(report.copiedMedia===1&&report.missingMedia===1,'缺失文件报告不准确');this.assert(fs.accessSync(dir+'/Photos/1_'+m.name),'实际照片未导出');await zlib.compressFile(stage,this.ctx.filesDir+'/verified_export.zip',{});this.assert((await fs.stat(this.ctx.filesDir+'/verified_export.zip')).size>0,'ZIP 文件为空');});
  await this.checkVideo('原生视频水印与音轨',async()=>{const bytes=await this.ctx.resourceManager.getRawFileContent('video_fixture.mp4');const source=this.ctx.filesDir+'/video_fixture.mp4',output=this.ctx.filesDir+'/video_result.mp4';await files.write(source,bytes.buffer as ArrayBuffer);snap.watermark.style='INFO_BOARD';const pm=watermarkPixelMap(320,240,snap);let rgba=new ArrayBuffer(pm.getPixelBytesNumber());await pm.readPixelsToBuffer(rgba);console.info('SITECAM_PIXELS '+JSON.stringify(await pm.getImageInfo()));await pm.release();await nativeVideo.transcode(source,output,rgba,320,240);await checkVideoFrames(source,output,rgba);});
  if(AppStorage.get<boolean>('seedQA')) {const mainContext=this.ctx.createModuleContext('entry');const db=new Store();await db.open(mainContext);const existing=await db.projects();if(!existing.some(p=>p.name==='鸿蒙适配验收')){for(let i=0;i<5;i++){const p=new Project();p.name=i===0?'鸿蒙适配验收':`现场记录 ${i+1}`;p.route='北段雨水管';p.address=project.address;await db.putProject(p);if(i===0){this.sample.projectId=p.id;await db.putMedia(this.sample);db.settings.currentProject=p.id;}}db.settings.guideDone=true;db.settings.permissionHandled=true;await db.saveSettings();}await db.close();}
  this.sampleProject=project;
  const f=fs.openSync(this.ctx.filesDir+'/verification.json',fs.OpenMode.CREATE|fs.OpenMode.READ_WRITE|fs.OpenMode.TRUNC);fs.writeSync(f.fd,JSON.stringify(this.results,null,2));fs.closeSync(f);this.finished=true;
 }
 @Builder coverPreview(){Column({space:12}){Text('小折叠外屏布局预览（模拟尺寸）').fontSize(16);Text(`${this.coverSizes[this.coverSize][0]} × ${this.coverSizes[this.coverSize][1]} · 点击 ${this.coverTaps}`).id('cover-qa-status');Stack({alignContent:Alignment.TopStart}){Rect().width('100%').height('100%').fill('#263238');FoldCoverControls({panelWidth:cameraLayout(this.coverSizes[this.coverSize][0],this.coverSizes[this.coverSize][1],3/4,false,-1,0,true).controlsWidth,panelHeight:cameraLayout(this.coverSizes[this.coverSize][0],this.coverSizes[this.coverSize][1],3/4,false,-1,0,true).controlsHeight,canCapture:true,canSwitch:true,onCapture:()=>this.coverTaps++}).position({x:cameraLayout(this.coverSizes[this.coverSize][0],this.coverSizes[this.coverSize][1],3/4,false,-1,0,true).controlsX,y:cameraLayout(this.coverSizes[this.coverSize][0],this.coverSizes[this.coverSize][1],3/4,false,-1,0,true).controlsY});}.width(this.coverSizes[this.coverSize][0]).height(this.coverSizes[this.coverSize][1]).id('cover-qa-frame');Button('下一尺寸').onClick(()=>this.coverSize=(this.coverSize+1)%this.coverSizes.length);Button('返回测试').onClick(()=>this.coverDemo=false);}.width('100%').height('100%').justifyContent(FlexAlign.Center);}
 build(){if(this.coverDemo){this.coverPreview();}else{Column(){Text(this.finished?'测试完成':'正在验收').fontSize(24);if(this.finished){Button('小外屏布局预览').onClick(()=>this.coverDemo=true);Row(){Button('验证相册副本').onClick(()=>this.check('系统相册副本保存与原件保留',async()=>{const files=new MediaService(this.ctx);const uri=await files.albumCopy(this.sample);this.assert(!!uri&&fs.accessSync(this.sample.path),'副本未保存或原件丢失');}));Button('验证文件夹导出').onClick(()=>this.check('系统目录导出',async()=>{const exporter=new ExportService(this.ctx,new MediaService(this.ctx));this.sample.projectId=this.sampleProject.id;const path=await exporter.run([this.sampleProject],[this.sample],true,-1,()=>{});this.assert(fs.accessSync(path),'导出目录不可访问');const dir=path+'/鸿蒙验收工程_p'+this.sampleProject.id;const report=JSON.parse(fs.readTextSync(dir+'/export_report.json')) as ExportReport;this.assert(report.copiedMedia===1&&report.missingMedia===0,'目录中的实际媒体数量错误');const source=image.createImageSource(dir+'/'+report.files[0].exportPath);try{const info=await source.getImageInfo();this.assert(info.size.width>0&&info.size.height>0,'目录成片无法解码');}finally{await source.release();}await new MediaService(this.ctx).write(this.ctx.filesDir+'/directory_result.txt',new util.TextEncoder().encodeInto(path).buffer as ArrayBuffer);}));}}Scroll(){Column(){ForEach(this.results,(r: Result)=>{Text(`${r.skipped?'跳过':r.pass?'通过':'失败'} · ${r.name}\n${r.message}`).fontSize(14).fontColor(r.pass?'#167340':'#C03030').padding(6);});}}.layoutWeight(1);}.padding(18).height('100%');}}
}
