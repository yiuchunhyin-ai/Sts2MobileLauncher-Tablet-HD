using System;
using System.IO;
using System.Linq;
using System.Reflection;
using Mono.Cecil;
using Mono.Cecil.Cil;

/// <summary>
/// 零硬依赖 Mono.Cecil 注入器：
/// 在 STS2Mobile.ModEntry::Apply() 开头注入一个无硬程序集引用的反射调用方法
/// TryInitDesktopCompat()，调用 STS2DesktopCompat.DesktopCompatBootstrap::Initialize()。
/// - 幂等：已存在 TryInitDesktopCompat 方法则跳过；
/// - 安全：全部包裹在 try/catch(Exception) 内，即使 STS2DesktopCompat.dll 缺失也不影响游戏启动。
/// </summary>
internal static class Program
{
    private const string HelperMethodName = "__Sts2HdTryInitDesktopCompat";
    private const string TargetTypeAqn = "STS2DesktopCompat.DesktopCompatBootstrap, STS2DesktopCompat";
    private const string TargetMethodName = "Initialize";

    private static int Main(string[] args)
    {
        if (args.Length < 1)
        {
            Console.Error.WriteLine("Usage: CompatInjector <path-to-STS2Mobile.dll>");
            return 2;
        }
        string dllPath = Path.GetFullPath(args[0]);
        if (!File.Exists(dllPath))
        {
            Console.Error.WriteLine($"DLL not found: {dllPath}");
            return 2;
        }

        string tempOut = dllPath + ".injected.tmp";
        bool modified;
        using (var module = ModuleDefinition.ReadModule(dllPath, new ReaderParameters { InMemory = true, ReadWrite = false }))
        {
            var modEntry = module.Types.FirstOrDefault(t => t.FullName == "STS2Mobile.ModEntry");
            if (modEntry == null)
            {
                Console.Error.WriteLine($"SKIP: STS2Mobile.ModEntry not found in {dllPath}");
                return 0;
            }
            var applyMethod = modEntry.Methods.FirstOrDefault(m => m.Name == "Apply" && m.IsStatic && m.Parameters.Count == 0);
            if (applyMethod == null || !applyMethod.HasBody)
            {
                Console.Error.WriteLine($"SKIP: ModEntry.Apply() not found in {dllPath}");
                return 0;
            }
            var il = applyMethod.Body.GetILProcessor();
            var existingHelper = modEntry.Methods.FirstOrDefault(m => m.Name == HelperMethodName);
            if (existingHelper != null)
            {
                // 若此前已注入过但位置在 HarmonyAndroidCompat.Initialize() 之前，先移除旧 call 再重新放到正确位置
                var oldCalls = applyMethod.Body.Instructions
                    .Where(i => i.OpCode == OpCodes.Call && i.Operand is MethodReference m && m.Name == HelperMethodName)
                    .ToList();
                var initCall = applyMethod.Body.Instructions.FirstOrDefault(ins =>
                    (ins.OpCode == OpCodes.Call || ins.OpCode == OpCodes.Callvirt)
                    && ins.Operand is MethodReference mr
                    && mr.DeclaringType != null
                    && mr.DeclaringType.FullName.Contains("HarmonyAndroidCompat")
                    && mr.Name == "Initialize");
                bool alreadyAfterInit = initCall != null
                    && oldCalls.Count == 1
                    && applyMethod.Body.Instructions.IndexOf(oldCalls[0]) > applyMethod.Body.Instructions.IndexOf(initCall);
                if (alreadyAfterInit)
                {
                    Console.WriteLine($"ALREADY_INJECTED: {dllPath}");
                    return 0;
                }
                foreach (var c in oldCalls)
                {
                    il.Remove(c);
                }
                if (initCall != null)
                {
                    il.InsertAfter(initCall, il.Create(OpCodes.Call, existingHelper));
                    Console.WriteLine($"RELOCATED_OK: {dllPath} (after_HarmonyAndroidCompat.Initialize)");
                }
                else
                {
                    var lastRet = applyMethod.Body.Instructions.LastOrDefault(i => i.OpCode == OpCodes.Ret);
                    if (lastRet != null)
                        il.InsertBefore(lastRet, il.Create(OpCodes.Call, existingHelper));
                    else
                        il.InsertBefore(applyMethod.Body.Instructions[0], il.Create(OpCodes.Call, existingHelper));
                    Console.WriteLine($"RELOCATED_OK: {dllPath} (before_final_ret)");
                }
                module.Write(tempOut);
                modified = true;
            }
            else
            {
                var applyMethodCheck = applyMethod;
                var helper = BuildReflectionHelper(module);
                modEntry.Methods.Add(helper);

                Instruction anchor = null;
                foreach (var ins in applyMethodCheck.Body.Instructions)
                {
                    if ((ins.OpCode == OpCodes.Call || ins.OpCode == OpCodes.Callvirt)
                        && ins.Operand is MethodReference mr
                        && mr.DeclaringType != null
                        && mr.DeclaringType.FullName.Contains("HarmonyAndroidCompat")
                        && mr.Name == "Initialize")
                    {
                        anchor = ins;
                        break;
                    }
                }
                if (anchor != null)
                {
                    il.InsertAfter(anchor, il.Create(OpCodes.Call, helper));
                    Console.WriteLine($"  hook_point=after_HarmonyAndroidCompat.Initialize");
                }
                else
                {
                    var lastRet = applyMethodCheck.Body.Instructions.LastOrDefault(i => i.OpCode == OpCodes.Ret);
                    if (lastRet != null)
                    {
                        il.InsertBefore(lastRet, il.Create(OpCodes.Call, helper));
                        Console.WriteLine($"  hook_point=before_final_ret");
                    }
                    else
                    {
                        il.InsertBefore(applyMethodCheck.Body.Instructions[0], il.Create(OpCodes.Call, helper));
                        Console.WriteLine($"  hook_point=entry_fallback");
                    }
                }

                module.Write(tempOut);
                modified = true;
            }
        }

        if (modified)
        {
            File.Copy(tempOut, dllPath, overwrite: true);
            File.Delete(tempOut);
            Console.WriteLine($"INJECTED_OK: {dllPath}");
        }
        return 0;
    }

    private static MethodDefinition BuildReflectionHelper(ModuleDefinition module)
    {
        var typeSystem = module.TypeSystem;
        var helper = new MethodDefinition(
            HelperMethodName,
            Mono.Cecil.MethodAttributes.Private | Mono.Cecil.MethodAttributes.Static | Mono.Cecil.MethodAttributes.HideBySig,
            typeSystem.Void
        );

        var typeRef = module.ImportReference(typeof(Type));
        var methodInfoRef = module.ImportReference(typeof(MethodInfo));
        var methodBaseRef = module.ImportReference(typeof(MethodBase));
        var exceptionRef = module.ImportReference(typeof(Exception));
        var bindingFlagsRef = module.ImportReference(typeof(BindingFlags));

        var getTypeMethod = module.ImportReference(typeof(Type).GetMethod("GetType", new[] { typeof(string), typeof(bool) }));
        var getMethodMethod = module.ImportReference(typeof(Type).GetMethod("GetMethod", new[] { typeof(string), typeof(BindingFlags) }));
        var invokeMethod = module.ImportReference(typeof(MethodBase).GetMethod("Invoke", new[] { typeof(object), typeof(object[]) }));

        var vType = new VariableDefinition(typeRef);
        var vMethod = new VariableDefinition(methodInfoRef);
        helper.Body.Variables.Add(vType);
        helper.Body.Variables.Add(vMethod);
        helper.Body.InitLocals = true;

        var il = helper.Body.GetILProcessor();
        var tryStart = il.Create(OpCodes.Ldstr, TargetTypeAqn);
        var endLeave = il.Create(OpCodes.Ret);
        var skipCall = il.Create(OpCodes.Leave_S, endLeave);
        var catchStart = il.Create(OpCodes.Pop);

        // try {
        //   Type t = Type.GetType(TargetTypeAqn, false);
        //   if (t != null) {
        //     MethodInfo m = t.GetMethod("Initialize", BindingFlags.Public | BindingFlags.Static);
        //     if (m != null) m.Invoke(null, null);
        //   }
        // } catch (Exception) { }
        il.Append(tryStart);
        il.Append(il.Create(OpCodes.Ldc_I4_0));
        il.Append(il.Create(OpCodes.Call, getTypeMethod));
        il.Append(il.Create(OpCodes.Stloc_0));
        il.Append(il.Create(OpCodes.Ldloc_0));
        il.Append(il.Create(OpCodes.Brfalse_S, skipCall));
        il.Append(il.Create(OpCodes.Ldloc_0));
        il.Append(il.Create(OpCodes.Ldstr, TargetMethodName));
        il.Append(il.Create(OpCodes.Ldc_I4, (int)(BindingFlags.Public | BindingFlags.Static)));
        il.Append(il.Create(OpCodes.Callvirt, getMethodMethod));
        il.Append(il.Create(OpCodes.Stloc_1));
        il.Append(il.Create(OpCodes.Ldloc_1));
        il.Append(il.Create(OpCodes.Brfalse_S, skipCall));
        il.Append(il.Create(OpCodes.Ldloc_1));
        il.Append(il.Create(OpCodes.Ldnull));
        il.Append(il.Create(OpCodes.Ldnull));
        il.Append(il.Create(OpCodes.Callvirt, invokeMethod));
        il.Append(il.Create(OpCodes.Pop));
        il.Append(skipCall);

        // catch (Exception) { }
        il.Append(catchStart);
        il.Append(il.Create(OpCodes.Leave_S, endLeave));
        il.Append(endLeave);

        helper.Body.ExceptionHandlers.Add(new ExceptionHandler(ExceptionHandlerType.Catch)
        {
            TryStart = tryStart,
            TryEnd = catchStart,
            HandlerStart = catchStart,
            HandlerEnd = endLeave,
            CatchType = exceptionRef
        });

        return helper;
    }
}
