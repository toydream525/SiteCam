export function validPhotoRotation(value:number|undefined):boolean {
  return value===0||value===90||value===180||value===270;
}

export class GravityPhotoOrientation {
  private stable:number=-1;
  private candidate:number=-1;
  private candidateAt:number=0;
  private validAt:number=0;

  update(x:number,y:number,z:number,now:number):void {
    const xy=Math.hypot(x,y),total=Math.hypot(x,y,z);
    if(!Number.isFinite(total)||total<5||xy<total*.55)return;
    const angle=((90-Math.round(Math.atan2(y,-x)*180/Math.PI))%360+360)%360;
    const quantized=(Math.round(angle/90)*90)%360;
    const distance=Math.abs(((angle-this.stable+540)%360)-180);
    if(this.stable>=0&&distance<55){this.validAt=now;this.candidate=-1;return;}
    if(quantized!==this.candidate){this.candidate=quantized;this.candidateAt=now;return;}
    if(now-this.candidateAt>=180){this.stable=quantized;this.validAt=now;}
  }

  current(now:number):number {
    return this.stable>=0&&now-this.validAt<1500?this.stable:-1;
  }
  reset():void {
    this.stable=-1;this.candidate=-1;this.candidateAt=0;this.validAt=0;
  }
}

export class PhotoRotationDecision {
  rotation:number=0;
  source:string='unavailable';
  device:number=0;
}

export function decidePhotoRotation(api:number,auto:boolean,displayDevice:number,gravity:number,
  system:()=>number|undefined,supplied:(angle:number)=>number|undefined):PhotoRotationDecision {
  const result=new PhotoRotationDecision();
  result.device=auto&&gravity>=0?gravity:displayDevice;
  if(auto&&api>=23){
    try{
      const value=system();
      if(validPhotoRotation(value)){result.rotation=value as number;result.source='system';return result;}
    }catch(e){}
  }
  try{
    const value=supplied(result.device);
    if(validPhotoRotation(value)){
      result.rotation=value as number;
      result.source=auto&&gravity>=0?'gravity':'display';
    }
  }catch(e){}
  return result;
}

export class PhotoFrameDecision {
  rotation:number=0;
  scene:number=0;
}
export function photoSceneRatio(scene:number):number {return scene%180===0?3/4:4/3;}

export function photoPixelRatio(width:number,height:number):number {return width>height?4/3:3/4;}
