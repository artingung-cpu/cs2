using UnrealBuildTool;
using System.Collections.Generic;

public class TacticalStrike2EditorTarget : TargetRules
{
    public TacticalStrike2EditorTarget(TargetInfo Target) : base(Target)
    {
        Type = TargetType.Editor;
        DefaultBuildSettings = BuildSettingsVersion.V5;
        IncludeOrderVersion = EngineIncludeOrderVersion.Unreal5_5;
        ExtraModuleNames.Add("TacticalStrike2");
    }
}
