




























import BuildProfile from 'BuildProfile';

export class Log {
  
  static readonly verbose: boolean = BuildProfile.DEBUG;

  
  static i(msg: string): void {
    if (Log.verbose) {
      console.info(msg);
    }
  }

  
  static w(msg: string): void {
    console.warn(msg);
  }

  
  static e(msg: string): void {
    console.error(msg);
  }
}
