using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.Json;

namespace ICQMessengerWindows;

public sealed class SavedLogin
{
    public string Email { get; set; } = "";
    public string Password { get; set; } = "";
    public string Nickname { get; set; } = "";
}

public static class LoginStore
{
    static readonly string FilePath = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "ICQMessengerWindows", "login.dat");

    [StructLayout(LayoutKind.Sequential)]
    struct DATA_BLOB { public int cbData; public IntPtr pbData; }

    [DllImport("crypt32.dll", SetLastError = true)]
    static extern bool CryptProtectData(ref DATA_BLOB pDataIn, string? szDataDescr, IntPtr pOptionalEntropy, IntPtr pvReserved, IntPtr pPromptStruct, int dwFlags, ref DATA_BLOB pDataOut);

    [DllImport("crypt32.dll", SetLastError = true)]
    static extern bool CryptUnprotectData(ref DATA_BLOB pDataIn, StringBuilder? ppszDataDescr, IntPtr pOptionalEntropy, IntPtr pvReserved, IntPtr pPromptStruct, int dwFlags, ref DATA_BLOB pDataOut);

    public static SavedLogin Load()
    {
        try
        {
            if (!File.Exists(FilePath)) return new SavedLogin();
            return JsonSerializer.Deserialize<SavedLogin>(Unprotect(File.ReadAllBytes(FilePath))) ?? new SavedLogin();
        }
        catch { return new SavedLogin(); }
    }

    public static void Save(SavedLogin value)
    {
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(FilePath)!);
            File.WriteAllBytes(FilePath, Protect(JsonSerializer.SerializeToUtf8Bytes(value)));
        }
        catch { }
    }

    public static void Clear()
    {
        try { if (File.Exists(FilePath)) File.Delete(FilePath); } catch { }
    }

    static byte[] Protect(byte[] bytes)
    {
        var input = new DATA_BLOB { cbData = bytes.Length, pbData = Marshal.AllocHGlobal(bytes.Length) };
        Marshal.Copy(bytes, 0, input.pbData, bytes.Length);
        try
        {
            var output = new DATA_BLOB();
            if (!CryptProtectData(ref input, "ICQ Messenger login", IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, 0, ref output))
                throw new System.ComponentModel.Win32Exception(Marshal.GetLastWin32Error());
            try
            {
                var result = new byte[output.cbData];
                Marshal.Copy(output.pbData, result, 0, output.cbData);
                return result;
            }
            finally { if (output.pbData != IntPtr.Zero) Marshal.FreeHGlobal(output.pbData); }
        }
        finally { Marshal.FreeHGlobal(input.pbData); }
    }

    static byte[] Unprotect(byte[] bytes)
    {
        var input = new DATA_BLOB { cbData = bytes.Length, pbData = Marshal.AllocHGlobal(bytes.Length) };
        Marshal.Copy(bytes, 0, input.pbData, bytes.Length);
        try
        {
            var output = new DATA_BLOB();
            if (!CryptUnprotectData(ref input, null, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, 0, ref output))
                throw new System.ComponentModel.Win32Exception(Marshal.GetLastWin32Error());
            try
            {
                var result = new byte[output.cbData];
                Marshal.Copy(output.pbData, result, 0, output.cbData);
                return result;
            }
            finally { if (output.pbData != IntPtr.Zero) Marshal.FreeHGlobal(output.pbData); }
        }
        finally { Marshal.FreeHGlobal(input.pbData); }
    }
}