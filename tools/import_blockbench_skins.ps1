param(
    [string]$SourceDirectory = "$PSScriptRoot/blockbench-skins/models",
    [string]$SkinId
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$assets = Join-Path $projectRoot 'src/main/resources/assets/habitrain_skins'
$catalog = Get-Content -LiteralPath "$PSScriptRoot/blockbench-skins/catalog.json" -Raw | ConvertFrom-Json
if ($SkinId) {
    $catalog = @($catalog | Where-Object { $_.id -eq $SkinId })
    if ($catalog.Count -eq 0) { throw "Unknown skin id: $SkinId" }
}
$utf8 = [System.Text.UTF8Encoding]::new($false)
$referenceMesh = Get-Content -LiteralPath "$assets/geometry/emerald_claw.json" -Raw | ConvertFrom-Json -Depth 100
$referenceModel = Get-Content -LiteralPath "$assets/models/item/skins/knife/emerald_claw.json" -Raw | ConvertFrom-Json -Depth 100
$referenceExtent = @(foreach ($axis in 0..2) {
    $coordinates = @($referenceMesh.quads | ForEach-Object { $_.vertices } | ForEach-Object { $_[$axis] })
    $limits = $coordinates | Measure-Object -Minimum -Maximum
    $limits.Maximum - $limits.Minimum
})
$referenceLength = ($referenceExtent | Measure-Object -Maximum).Maximum

function Get-VisibleLength($elements) {
    $minimum = @([double]::PositiveInfinity, [double]::PositiveInfinity, [double]::PositiveInfinity)
    $maximum = @([double]::NegativeInfinity, [double]::NegativeInfinity, [double]::NegativeInfinity)
    foreach ($element in $elements) {
        foreach ($x in @($element.from[0], $element.to[0])) {
            foreach ($y in @($element.from[1], $element.to[1])) {
                foreach ($z in @($element.from[2], $element.to[2])) {
                    $point = @($x, $y, $z)
                    if ($element.rotation) {
                        $rotation = $element.rotation
                        $axis = @('x', 'y', 'z').IndexOf($rotation.axis)
                        $u = ($axis + 1) % 3; $v = ($axis + 2) % 3
                        $angle = $rotation.angle * [Math]::PI / 180
                        $cos = [Math]::Cos($angle); $sin = [Math]::Sin($angle)
                        $a = $point[$u] - $rotation.origin[$u]
                        $b = $point[$v] - $rotation.origin[$v]
                        $rescale = if ($rotation.rescale) { 1 / $cos } else { 1 }
                        $point[$u] = $rotation.origin[$u] + ($a * $cos - $b * $sin) * $rescale
                        $point[$v] = $rotation.origin[$v] + ($a * $sin + $b * $cos) * $rescale
                    }
                    foreach ($axis in 0..2) {
                        $minimum[$axis] = [Math]::Min($minimum[$axis], $point[$axis])
                        $maximum[$axis] = [Math]::Max($maximum[$axis], $point[$axis])
                    }
                }
            }
        }
    }
    (@(0..2 | ForEach-Object { $maximum[$_] - $minimum[$_] }) | Measure-Object -Maximum).Maximum
}

function Write-Json($path, $value) {
    [System.IO.Directory]::CreateDirectory((Split-Path $path -Parent)) | Out-Null
    [System.IO.File]::WriteAllText($path, ($value | ConvertTo-Json -Depth 100) + "`n", $utf8)
}

function Assert-Groups($nodes) {
    foreach ($node in $nodes) {
        if ($node -is [string]) { continue }
        if ($node.export -eq $false -or $node.visibility -eq $false -or
                @($node.rotation | Where-Object { $_ -ne 0 }).Count -gt 0) {
            throw "Unsupported hidden or rotated group: $($node.name)"
        }
        Assert-Groups $node.children
    }
}

function Transform-Point($point, $center, [double]$scale) {
    ,@(0..2 | ForEach-Object { [Math]::Round(8 + ($point[$_] - $center[$_]) * $scale, 6) })
}

function Hand-Display($grip, [double]$scale, [double]$yaw, [double]$roll, [bool]$left, [bool]$firstPerson) {
    $z = $roll * [Math]::PI / 180
    $y = $yaw * [Math]::PI / 180
    $x1 = ($grip[0] - 8) * [Math]::Cos($z) - ($grip[1] - 8) * [Math]::Sin($z)
    $y1 = ($grip[0] - 8) * [Math]::Sin($z) + ($grip[1] - 8) * [Math]::Cos($z)
    $z1 = $grip[2] - 8
    $rx = $x1 * [Math]::Cos($y) + $z1 * [Math]::Sin($y)
    $rz = -$x1 * [Math]::Sin($y) + $z1 * [Math]::Cos($y)
    # The third-person palm anchor follows the shared pistol display transforms.
    # First-person offsets leave the grip at the lower corner of the screen.
    $target = if ($firstPerson) { @(1, 1, 1) } else { @(0, -2, 2) }
    $translation = @(($target[0] - $scale * $rx), ($target[1] - $scale * $y1), ($target[2] - $scale * $rz))
    if ($left) { $yaw = -$yaw; $roll = -$roll; $translation[0] = -$translation[0] }
    @{
        rotation = @(0, $yaw, $roll)
        translation = @($translation | ForEach-Object { [Math]::Round($_, 6) })
        scale = @($scale, $scale, $scale)
    }
}

foreach ($skin in $catalog) {
    $inputPath = Join-Path $SourceDirectory $skin.source
    $source = Get-Content -LiteralPath $inputPath -Raw | ConvertFrom-Json -Depth 100
    Assert-Groups $source.outliner
    if (@($source.animations).Count -gt 0) { throw "Animated input is not supported: $inputPath" }
    $center = @(); $extent = @()
    foreach ($axis in 0..2) {
        $coordinates = @($source.elements | ForEach-Object { $_.from[$axis]; $_.to[$axis] })
        $limits = $coordinates | Measure-Object -Minimum -Maximum
        $center += ($limits.Minimum + $limits.Maximum) / 2
        $extent += $limits.Maximum - $limits.Minimum
    }
    # A uniform change of model units preserves the source proportions and UVs.
    # Display transforms match the visible length of the emerald claw after fitting 0..16.
    $longest = ($extent | Measure-Object -Maximum).Maximum
    $unitScale = 14.8 / $longest
    $textures = [ordered]@{}
    for ($i = 0; $i -lt $source.textures.Count; $i++) {
        $texture = $source.textures[$i]
        if (!$texture.source.StartsWith('data:image/png;base64,')) { throw "Texture must be an embedded PNG: $inputPath" }
        $suffix = if ($source.textures.Count -eq 1) { '' } else { "_$i" }
        $reference = "habitrain_skins:item/skins/$($skin.type)/$($skin.id)$suffix"
        $textures["$i"] = $reference
        $texturePath = Join-Path $assets "textures/item/skins/$($skin.type)/$($skin.id)$suffix.png"
        [System.IO.Directory]::CreateDirectory((Split-Path $texturePath -Parent)) | Out-Null
        [System.IO.File]::WriteAllBytes($texturePath, [Convert]::FromBase64String($texture.source.Split(',')[1]))
    }
    $textures['particle'] = $textures['0']
    $elements = @()
    foreach ($cube in $source.elements) {
        if ($cube.type -ne 'cube' -or $cube.box_uv -or $cube.inflate -ne 0 -or $cube.visibility -eq $false) {
            throw "Unsupported cube: $($cube.name)"
        }
        $faces = [ordered]@{}
        foreach ($faceProperty in $cube.faces.psobject.Properties) {
            $face = $faceProperty.Value
            if ($null -eq $face.texture) { continue }
            $index = [int]$face.texture
            if ($index -lt 0 -or $index -ge $source.textures.Count) { throw "Invalid texture on $($cube.name)" }
            $texture = $source.textures[$index]
            $uvWidth = if ($texture.uv_width) { $texture.uv_width } else { $source.resolution.width }
            $uvHeight = if ($texture.uv_height) { $texture.uv_height } else { $source.resolution.height }
            $converted = [ordered]@{
                uv = @([Math]::Round(16 * $face.uv[0] / $uvWidth, 6),
                       [Math]::Round(16 * $face.uv[1] / $uvHeight, 6),
                       [Math]::Round(16 * $face.uv[2] / $uvWidth, 6),
                       [Math]::Round(16 * $face.uv[3] / $uvHeight, 6))
                texture = "#$index"
            }
            if ($face.rotation) { $converted['rotation'] = $face.rotation }
            $faces[$faceProperty.Name] = $converted
        }
        $element = [ordered]@{
            name = $cube.name
            from = (Transform-Point $cube.from $center $unitScale)
            to = (Transform-Point $cube.to $center $unitScale)
            faces = $faces
        }
        $rotatedAxes = @(0..2 | Where-Object { $cube.rotation[$_] -ne 0 })
        if ($rotatedAxes.Count -gt 1) { throw "Multiple rotation axes on $($cube.name)" }
        if ($rotatedAxes.Count -eq 1) {
            $axis = $rotatedAxes[0]; $angle = $cube.rotation[$axis]
            if ($angle -notin @(-45, -22.5, 0, 22.5, 45)) { throw "Invalid rotation on $($cube.name)" }
            $element['rotation'] = @{
                origin = (Transform-Point $cube.origin $center $unitScale)
                axis = @('x', 'y', 'z')[$axis]
                angle = $angle
                rescale = [bool]$cube.rescale
            }
        }
        if ($cube.light_emission) { $element['light_emission'] = $cube.light_emission }
        $elements += $element
    }
    # Measure the visible geometry, including element rotations, rather than the
    # raw cube endpoints (the Astro Grenade's diagonal needle changes its bounds).
    $sizeRatio = $referenceLength / (Get-VisibleLength $elements)
    $heldScale = $sizeRatio * $referenceModel.display.thirdperson_righthand.scale[0]
    $firstPersonScale = $sizeRatio * $referenceModel.display.firstperson_righthand.scale[0]
    $guiScale = $sizeRatio * $referenceModel.display.gui.scale[0]
    $groundScale = $sizeRatio * $referenceModel.display.ground.scale[0]
    $fixedScale = $sizeRatio * $referenceModel.display.fixed.scale[0]
    $grip = Transform-Point $skin.grip $center $unitScale
    $yaw = if ($skin.type -eq 'grenade') { 0 } else { -90 }
    if ($null -ne $skin.heldYaw) { $yaw = $skin.heldYaw }
    $roll = if ($skin.type -eq 'knife') { -45 } else { 0 }
    $guiYaw = if ($null -ne $skin.guiYaw) { $skin.guiYaw } else { -20 }
    $display = [ordered]@{
        gui = @{ rotation = @(10, $guiYaw, -25); translation = @(0,0,0); scale = @($guiScale,$guiScale,$guiScale) }
        ground = @{ rotation = @(0,0,0); translation = @(0,2,0); scale = @($groundScale,$groundScale,$groundScale) }
        fixed = @{ rotation = @(0,180,0); translation = @(0,0,0); scale = @($fixedScale,$fixedScale,$fixedScale) }
        thirdperson_righthand = (Hand-Display $grip $heldScale $yaw $roll $false $false)
        thirdperson_lefthand = (Hand-Display $grip $heldScale $yaw $roll $true $false)
        firstperson_righthand = (Hand-Display $grip $firstPersonScale $yaw $roll $false $true)
        firstperson_lefthand = (Hand-Display $grip $firstPersonScale $yaw $roll $true $true)
    }
    $model = [ordered]@{
        credit = "Imported from $($skin.source) by tools/import_blockbench_skins.ps1"
        ambientocclusion = $false
        gui_light = 'side'
        textures = $textures
        display = $display
        elements = $elements
    }
    $modelPath = Join-Path $assets "models/item/skins/$($skin.type)/$($skin.id).json"
    Write-Json $modelPath $model
    Write-Json ($modelPath.Replace('.json', '_in_hand.json')) @{
        parent = "habitrain_skins:item/skins/$($skin.type)/$($skin.id)"
    }
    Write-Host "$($skin.type)/$($skin.id): $($elements.Count) cubes, original embedded PNG, two model variants"
}
