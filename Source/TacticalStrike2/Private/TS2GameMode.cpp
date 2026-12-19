#include "TS2GameMode.h"
#include "TS2PlayerCharacter.h"

ATS2GameMode::ATS2GameMode()
{
    DefaultPawnClass = ATS2PlayerCharacter::StaticClass();
}
