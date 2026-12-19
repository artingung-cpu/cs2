#pragma once

#include "CoreMinimal.h"
#include "GameFramework/Character.h"
#include "TS2PlayerCharacter.generated.h"

class UCameraComponent;

UCLASS()
class TACTICALSTRIKE2_API ATS2PlayerCharacter : public ACharacter
{
    GENERATED_BODY()

public:
    ATS2PlayerCharacter();

protected:
    virtual void BeginPlay() override;
    virtual void SetupPlayerInputComponent(UInputComponent* PlayerInputComponent) override;

    void MoveForward(float Value);
    void MoveRight(float Value);
    void Turn(float Value);
    void LookUp(float Value);

    UPROPERTY(VisibleAnywhere, BlueprintReadOnly, Category = "Camera")
    TObjectPtr<UCameraComponent> FirstPersonCamera;
};
