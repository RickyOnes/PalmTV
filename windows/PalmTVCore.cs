using System;
using System.Runtime.InteropServices;
using System.Text;

namespace PalmTVDesktop;

















internal static class PalmTVCore
{
    const string Dll = "PalmTVCore.dll";

    
    internal static string LastSignError { get; private set; } = "";

    
    
    

    const int CkeyCap = 1024;   

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern int ysp_self_gen_ckey(
        byte[] outBuf, int cap, long tsSec,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string cnlid,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string guid);

    
    
    
    
    
    
    internal static string? GenCKeyAndroid(string cnlid, long tsSec, string guid)
    {
        try
        {
            var b = new byte[CkeyCap];
            int n = ysp_self_gen_ckey(b, b.Length, tsSec, cnlid, guid);
            if (n <= 0) { LastSignError = $"ysp_self_gen_ckey rc={n}"; return null; }
            int z = Array.IndexOf(b, (byte)0);
            if (z < 0) z = b.Length;
            return z == 0 ? null : Encoding.ASCII.GetString(b, 0, z);
        }
        catch (Exception ex)
        {
            LastSignError = ex.Message;
            return null;
        }
    }

    
    
    

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern int jstv_sign_query(
        [MarshalAs(UnmanagedType.LPUTF8Str)] string streamId,
        long unixSec, byte[] outBuf, UIntPtr outCap);

    
    
    
    
    
    internal static string? JstvSignQuery(string streamId, long unixSec)
    {
        try
        {
            var b = new byte[256];
            int rc = jstv_sign_query(streamId, unixSec, b, (UIntPtr)b.Length);
            if (rc != 0)
            {
                LastSignError = $"jstv_sign_query rc={rc}";
                return null;
            }
            int z = Array.IndexOf(b, (byte)0);
            if (z < 0) z = b.Length;
            return z == 0 ? null : Encoding.ASCII.GetString(b, 0, z);
        }
        catch (Exception ex)
        {
            LastSignError = ex.Message;
            return null;
        }
    }
}
