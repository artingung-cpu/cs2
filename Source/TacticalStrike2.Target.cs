using UnrealBuildTool;
using System.Collections.Generic;

public class TacticalStrike2Target : TargetRules
{
    public TacticalStrike2Target(TargetInfo Target) : base(Target)
    {
        Type = TargetType.Game;
        DefaultBuildSettings = BuildSettingsVersion.V5;
        IncludeOrderVersion = EngineIncludeOrderVersion.Unreal5_5;
        ExtraModuleNames.Add("TacticalStrike2");
    }
}
