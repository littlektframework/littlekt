# Changelog

## 0.15.0 (SNAPSHOT)

### Changes

- Sample directional & spot shadow maps with 4 lookups instead of 9, for the same soft edges.
- Skip the textures of `LayeredMaterial` layers with no weight at a pixel.
- Skip shadow lookups & lighting for lights behind a surface.
- Fix sounds nearer than their `refDistance` playing louder than their volume on desktop.

## 0.14.0

### Breaking

- BREAKING: Update desktop to `wgpu` `31` with our own `com.littlekt:wgpu` library instead of `wgpu4k-native`.
    - Migration: change imports of `io.ygdrasil.wgpu` and `ffi` to `com.littlekt.wgpu`, if you call wgpu yourself.
- BREAKING: Replace `TextureStatus.OUT_OF_MEMORY` & `TextureStatus.DEVICE_LOST` with `TextureStatus.ERROR`.
- BREAKING: Remove `Backend.DX11`, which `wgpu` never supported.
- BREAKING: GPU errors, such as invalid shaders, are logged on desktop instead of crashing the game, like on web.

### Changes

- Support `Feature.CLIP_DISTANCES` & `Feature.DUAL_SOURCE_BLENDING` on desktop.
- Fix labels & shaders with characters outside of ASCII being cut off on desktop.
- Fix `UniqueId` giving two threads the same first id, so a model loaded beside others could be drawn with the textures of another.
- Fix `TextureFormat.R16_FLOAT` creating an `RG16_FLOAT` texture on the JVM.

## 0.13.3

### Changes

- Save strings stored in `kvStorage` on the JVM while the game runs instead of only when it closes, so a crash no longer loses them.
- Fix a crash while saving `kvStorage` strings leaving half a file, and a file that can't be read being overwritten.
- Fix two running copies of a game overwriting each other's `kvStorage` strings.

## 0.13.2

### Breaking

- BREAKING: Update `LWJGL` from `3.3.6` to `3.4.3`, which calls native code through FFM instead of JNI.
    - Migration: move any LWJGL modules of your own to `3.4.3`.
- BREAKING: Linux ARM64 needs the libstdc++ of GCC `12` or newer.

### Changes

- Fix a crash when an `IndexedMesh` generates more vertices than its initial size.
- Fix a closed window's `Context` staying in memory on the JVM.
- A fat jar needs `Multi-Release: true` in its manifest to use FFM.

## 0.13.1

### Changes

- Fix the JVM sometimes crashing while decoding images, when a garbage collection freed the image's bytes mid decode.
- Fix the same for the pixels of cursors & window icons and the samples of audio clips on the JVM.

## 0.13.0

### Breaking

- BREAKING: Update minimum Kotlin to `2.5.0` on JS & Wasm and `2.4.0` on the JVM.
    - Migration: set your project's Kotlin plugin to `2.5.0`.
- BREAKING: `MeshPrimitive.visibleInstanceCount`, `markInstanceVisible`, `resetVisibility` & `writeVisibleInstanceData` are removed, and `forEachMeshPrimitive` no longer marks instances visible.
    - Migration: render nodes with `ModelBatch.render(node, ...)` and hide them with `Node3D.visible`.
- BREAKING: `ModelBatch.render(meshPrimitive, ...)` draws every instance of the primitive.
    - Migration: render the instance nodes instead to draw only some of them.
- BREAKING: Transparent PBR & Unlit materials use straight alpha blending.
    - Migration: stop premultiplying `baseColorFactor`.
- BREAKING: `GltfLoaderPbrConfig` falls back to a `PBRMaterial`.
    - Migration: `GltfLoaderConfig(modelConfig, PBRMaterialStrategy(), UnlitMaterialFallbackStrategy())` for the old Unlit fallback.
- BREAKING: `Node3D.destroy()` also removes the node from its parent.
- BREAKING: glTF skinned meshes get their own `MeshPrimitive`, and `Skin.root` is the shared parent or the mesh node.
    - Migration: look up skins per mesh node instead of one per glTF skin.
- BREAKING: `CanvasItem.visible = false` no longer sets its children's `visible` to false.
    - Migration: read `isVisibleInTree` for the effective visibility.
- BREAKING: `TextureProgress` draws its textures at the control's size, and `TOP_TO_BOTTOM` & `BOTTOM_TO_TOP` fill the named direction.
    - Migration: swap the vertical mode if you worked around it.
- BREAKING: `LightBuffer.pointLight` appends the light instead of taking an index.
    - Migration: call `resetLightCount()` then `pointLight(position, color, intensity, range)` per light.

### Changes

- Update `kotlin` from `2.3.0` to `2.5.0`.
- Fix multi-line & wrapped `Label` text staying aligned to a stale size, such as right-aligned lines drawn off-screen when the text was set before the label was sized.
- Fix glTF materials with a fractional `KHR_materials_emissive_strength` failing to load, and apply the strength to `emissiveFactor`.
- Fix a hidden, disabled or removed `Control` keeping keyboard focus, so keys like Space could still press a button no longer shown.
- Add `runHeadless` on the JVM to run a game without a window, step its frames with a fixed clock, send input and save frames as PNGs.
- Add `HeadlessContext.runScript` to drive a headless game from a text script.
- Add `Pixmap.writePng` on the JVM.
- Fix `CommandEncoder.copyTextureToBuffer` not being implemented on the JVM.
- Fix the JVM crashing instead of skipping the frame when the surface texture isn't ready.
- Add `Model.inertialize` to blend from the current pose and motion into clips switched to at once, so interrupts don't pop.
- Add `Model.playLayer` & `stopLayer` to play a clip over the others on only a mask of nodes, such as an attack on the upper body while the legs run, with `maskOf` to build the mask.
- Add `OcclusionCutout` on `PBREnvironment` to cut a dithered hole through `occlusionCutout` materials that hide a target.
- Add `EffectMaterial` & `EffectMaterialPipelineProvider` for mesh vfx with a scrolling mask, noise distortion & erosion, edge glow, a color ramp, fresnel and additive or alpha blending.
- Add `LayeredMaterial` & `LayeredMaterialPipelineProvider` to blend up to 4 PBR layers by a control texture or vertex colors, with height blending, triplanar or world mapping, anti tiling and macro variation.
- Add `materialBlock` & `surfaceInfoBlock` to `Standard.PBR.FragmentShader` so other materials can reuse PBR lighting.
- Add `FogEffect` for distance & height fog from the scene depth.
- Add `AmbientOcclusionEffect` for screen space ambient occlusion from the scene depth with a depth aware blur.
- Add `ColorGradeEffect` for lookup table color grading & `ColorGrade` to bake a lookup table from lift, gamma, gain, contrast, saturation, temperature & tint.
- Add camera matrices, `post_view_position` & `post_world_position` to `ShaderPostEffect`, uploaded by `setCamera`.
- Add `ParticleEmitter.sizeScale` to scale the particles spawned from then on.
- Add `TileableNoise` & `Textures.textureNoise` for tileable value & fbm noise.
- Add `PointLight.bounds` & `SpotLight.bounds` to keep a light inside a box, such as the room a lamp hangs in.
- Add `Node3D.visible` to hide nodes & single mesh primitive instances without detaching them.
- Add `Model.copy()` with its own skins & independently playable animations.
- Add `Animation.copy()` & `Skin.copy(root, joint)`.
- Add `PBRMaterialFallbackStrategy` & use it in `GltfLoaderPbrConfig`.
- Speed up `BillboardBatch` by filling its vertices & indices in plain arrays and copying them to the GPU buffers in bulk on flush.
- Speed up `IntBuffer` & `ShortBuffer` array puts on the JVM with bulk copies.
- Fix glTF meshes with three component vertex colors failing to load.
- Fix slow per element writes & reads of JVM buffers, which made filling vertex data several times slower than on web.
- Fix streamed local files, such as `.glb` models, not being found in a jar's resources on the JVM.
- Fix `Context.frameRateLimit` dropping to well under the limit when the screen's refresh rate isn't a multiple of it.
- Fix particles from `ParticleEmitter.burst` being smeared along the line from where the emitter last emitted.
- Fix `Node3D.destroy()` never returning for a node with children.
- Fix `Node3D.copy()` applying the transform of nested children twice.
- Fix material overrides drawing every instance of an instanced primitive.
- Fix instances rendered by other nodes or batches being drawn with any node of the same primitive.
- Fix glTF skins failing to load when a skinned mesh is listed before its joints.
- Fix meshes sharing a glTF skin breaking when one of them is detached.
- Fix glTF materials without a base color texture creating a zero sized texture.
- Fix transparent PBR & Unlit materials blending as premultiplied alpha.
- Fix right & middle mouse buttons being swapped on JS & Wasm.
- Fix `releaseCursor()` throwing on JS & Wasm.
- Fix web textures being fetched & decoded twice.
- Add `TabContainer` with the `tabContainer {}` builder.
- Add `CheckBox` with the `checkBox {}` builder.
- Add `OptionButton` & `PopupList` dropdowns with the `optionButton {}` builder.
- Add draggable `Window` with the `window {}` builder.
- Add `SpinBox` number field with scrubbing, step arrows & typing, and the `spinBox {}` builder.
- Add `checkBox`, `optionButton`, `popupList`, `spinBox` & `window` theme scopes.
- Fix disabled buttons still emitting presses & toggles.
- Add `CanvasItem.isVisibleInTree` & `Control.outermost`.
- Add `TextureRect.expandMode` & `TextureProgress.expandMode` to ignore the texture size for the minimum size.
- Add `scaleX` & `scaleY` to `BitmapFont.draw`.
- Add `uiInputSignals` & `focusNavigation` to `sceneGraph(context)`, plus `SceneGraph.focusNavigation` & `SceneGraph.UiInputSignals.Default`.
- Fix showing a node bringing back its hidden children.
- Fix anchoring a control wrapped by `Modifier.padding()` or `background()` leaving the wrapper at the top left.
- Fix `Node.context` throwing for nodes in a scene graph before `initialize()`.
- Fix focus neighbors picking hidden controls & hidden `CanvasLayerContainer`s taking hits.
- Fix `TextureProgress` vertical fill modes filling the wrong way and sliding instead of cropping.
- Fix `TextureProgress` nine patch swapping its top & bottom rows & skipping the foreground without a progress texture.
- Fix `NinePatch` sampling the wrong rows when cropped vertically & bleeding on vertical stretch.
- Fix `TextureRect` `KEEP_ASPECT_COVERED` ignoring the slice position.
- Fix `InputEvent.localY` docs: `0` is the bottom edge.
- Add `Flipbook` to play particle textures as a grid of frames.
- Add mesh particles with `ParticleEffect.mesh`, `ParticleMesh` shapes & `ParticleRenderer.light`.
- Add `ParticleBlend.OPAQUE` & `ParticleBlend.DISTORT`.
- Add `DistortionEffect` for heat haze & shockwaves.
- Add extra textures to `ShaderPostEffect` with `textureCount` & `setTexture`.
- Fix `Bloom` spreading NaN & infinite pixels into a black square.
- Add `ByteArray.readPixmap()` & `ByteArray.readTexture()` to decode PNG & JPEG bytes on every target.
- Add `SpriteBatch.setScissorRect` & `clearScissorRect` to clip draws without flushing.
- Add `SpriteBatch.bindGroupCacheSize` & release cached bind groups of released or recreated textures.
- Add `Texture.addInvalidationListener`, `removeInvalidationListener` & `notifyInvalidated`.
- Add `PointerType`, `Input.getPointerType` & `InputProcessor` pointer events with their type.
- Add `letterSpacing`, `lineSpacing` & `justify` to `GlyphLayout`, `FontCache`, `BitmapFont.draw` & `Label`.
- Add `letterSpacing` & `lineSpacing` to `BillboardBatch.drawText`.
- Make `RenderPassColorAttachmentDescriptor.view` & `resolveTarget` mutable to reuse a descriptor each frame.
- Reuse the native render pass descriptor on the JVM instead of allocating one per render pass.
- Add `Audio.createPcmOutput` & `PcmOutput` to stream raw samples written by a `PcmSource`.
- Add `AudioSamples`, `decodeAudioSamples`, `decodeWav` & `VfsFile.readAudioSamples` to decode WAV, OGG & MP3 to float samples.
- Add WAV `smpl` loop points & `cue ` markers to `AudioSamples`.
- Add `SpotLight` with `PBREnvironment.addSpotLight` & smooth inner to outer cone falloff.
- Add `SpotShadowMap` for shadow casting spot lights with PCF filtering.
- Add depth textures to `ShaderPostEffect` with `depthTextureCount`, `setDepthTexture`, `setCamera` & `post_linear_depth`.
- Make `PointLight`, `DirectionalLight` & `AmbientLight` fields mutable to change lights each frame.
- Fix point lights after a light without intensity reading stale light data.
- Fix `generateTangents` creating NaN tangents for triangles without uv variation & ignoring mirrored uvs.

## 0.12.0

### Breaking

- BREAKING: `Mat4.setToOrthographic` now maps depth to `[0, 1]` and fixes the y translation.
    - Migration: ortho content must be between `-near` & `-far` in view space. Move positive `z` to negative `z`.
- BREAKING: 3D `Camera.worldToScreen` & `Camera.screenToWorld` now use a screen `z` of `[0, 1]` instead of `[-1, 1]`.
    - Migration: use `z = 0f` for the near plane instead of `0.5f`.
- BREAKING: `TextureFormat.toNonSRGB()` now returns `BGRA8_UNORM` for `BGRA8_UNORM_SRGB`.
- BREAKING: `PBR` & `Unlit` shaders no longer gamma correct sRGB or float color targets.
    - Migration: lower any light intensities / colors that were bumped up to compensate.
- BREAKING: glTF base color & emissive textures load as sRGB, the rest as linear. `alphaCutoff` is only used for `MASK`.
- BREAKING: Remove `MeshPrimitive.instanceBuffers` & `MeshPrimitive.writeInstanceDataToBuffer()`.
    - Migration: `primitive.writeVisibleInstanceData(dst, dstOffset)`. Custom shaders use `models[input.instance_index]`.
- BREAKING: Replace `InstanceBuffers.updateStaticStorage` with `ensureCapacity`, `write` & `releasePending`.
- BREAKING: `MeshPrimitive.removeInstance` no longer preserves instance order.
- BREAKING: Replace `Environment.update(camera, dt)` with `Environment.beginView(camera, dt)`.
    - Migration: override `updateView` instead of `update`.
- BREAKING: `Environment` is now `Releasable`.
    - Migration: `environment.release()`
- BREAKING: `ModelBatch` per frame state now resets on `EngineStats.frame`.
    - Migration: call `EngineStats.resetPerFrameCounts()` each frame when not using a `Context`.
- BREAKING: `Material.update()` is only called once per frame.
    - Migration: use separate material instances for different values in the same frame.
- BREAKING: `Skin.writeToBuffer()` only uploads the joint transforms.
- BREAKING: `MaterialPipelineProvider.getMaterialPipeline()` & `BaseMaterialPipelineProvider.createMaterialPipeline()`
  take a `sampleCount`.
    - Migration: `MultisampleState(count = sampleCount)`
- BREAKING: `ModelBatch` skips a primitive when its provider returns `null` instead of throwing.
- BREAKING: Unlit glTF `MASK` materials are now alpha tested instead of blended.
- BREAKING: Scene graph signals can be invoked, so `onUpdate { }` inside a node's builder now connects to the node's
  signal instead of `Context.onUpdate`.
    - Migration: use `context.onUpdate { }` where a global update was intended.
- BREAKING: Replace `Quaternion.minus(Float)`, which scaled, with `Quaternion.times(Float)`.
    - Migration: `quat - 2f` -> `quat * 2f`
- BREAKING: `ModelBatch.removePipelineProvider()` returns the removed `MaterialPipelineProvider?`.
- BREAKING: JVM `Queue.writeBuffer` `dataOffset` is now in elements, matching web.
- BREAKING: `Node.equals` & `Node.hashCode` only use the node `id`.
- BREAKING: `Quaternion.isFuzzyEqual` takes a `Quaternion` and checks all four components instead of a `Vec2f`.
- BREAKING: `BoundingBox.hitDistanceSqr` returns the squared distance to the hit for any ray direction length.
- BREAKING: `Label` min height is now its line count times the font line height, like Godot, instead of an extra line.
    - Migration: set `minHeight` on labels that relied on the old taller size.
- BREAKING: `GlyphLayout.height` is now the cap height plus a line height per extra line. `Button` & `ProgressBar` min
  heights use the font line height, like `Label`.
    - Migration: set `minHeight` on buttons & progress bars that relied on the old taller size.
- BREAKING: Web buffers built from arrays, vfs reads, key-value loads, gzip output & pixmaps now end with `position` at the
  end, matching JVM.
    - Migration: call `flip()` before relative reads such as `readInt`.
- BREAKING: `createGPU*Buffer` with a `Buffer` copies the whole buffer instead of `position` to `limit`.
- BREAKING: `AnimationPlayer` frames now play at their real duration instead of up to 2x fast.
- BREAKING: New flat default scene graph theme built from a `ThemePalette`. Colors, drawables & margins changed.
    - Migration: use `createDefaultTheme(palette = ...)` or set your own `Theme` to change the look.
- BREAKING: `Mat4.scaleX/Y/Z`, `getScale` & `Mat3.getScale` now measure columns, so rotated non-uniform scale is correct.
- BREAKING: `Mat4.set(xAxis, yAxis, zAxis, pos)` now writes the axes as columns, so `setToWorld` returns a real world transform.
- BREAKING: `Mat4.setFromEulerAngles(pitch, yaw, roll)`, `Mat4.rotate(eulerX, eulerY, eulerZ)` & `Mat3.setFromEulerAngles` now use `YXZ` order like `Quaternion.setEuler`.
    - Migration: for the old order use `rotate(Vec3f.Z_AXIS, z).rotate(Vec3f.Y_AXIS, y).rotate(Vec3f.X_AXIS, x)`.
- BREAKING: `Vec2f.angleTo` is now positive counterclockwise, e.g. `X_AXIS.angleTo(Y_AXIS)` is 90 degrees.
    - Migration: swap the vectors or negate the result.
- BREAKING: `AnimationNode.applyTransformWeighted` is replaced by `resetBlend`, `blendTransform` & `applyBlend`, and `Animation.apply(dt)` no longer takes `firstWeightedTransform`.
    - Migration: blend clips with `Model.play` or `Model.setAnimationWeight` instead of calling `apply` per clip.
- BREAKING: `AudioClip.play` returns a sound id `Long`, and `AudioClip` & `Audio` have new members for spatial audio.
- BREAKING: Desktop clips played with `play` are now relative to the listener, so moving the `AudioListener` doesn't affect them.
- BREAKING: Vectors of different sizes are no longer equal, and `Quaternion` equals `MutableQuaternion` with the same values.
- BREAKING: Skinned meshes now apply each instance's transform, with `Skin` joints relative to `Skin.root`.
    - Migration: `get_skin_matrix(input)` now includes the instance transform and the skin bind group has a single `skin_joints` binding.
- BREAKING: The `Model` shader struct has new `skin` & `skin_fade` fields, so `MeshPrimitive.INSTANCE_DATA_SIZE` is now 28.
    - Migration: custom shaders calling `get_joint_matrix` now pass the `Model` instead of `model.skin`.
- BREAKING: `onResize` now runs once at the start of the next frame instead of for every size change.
- BREAKING: `Graphics.configureSurface()` now keeps the last present mode instead of resetting to `FIFO`.
- BREAKING: Rename 2D `Particle` & `ParticleSimulator` to `CpuParticle` & `CpuParticleSimulator`.
    - Migration: replace `Particle` with `CpuParticle` & `ParticleSimulator` with `CpuParticleSimulator`.
- BREAKING: `GlyphLayout.colors` is now an `IntArrayList` instead of a `List<Int>`.
    - Migration: read it with `colors[i]` & `colors.size` as before.
- BREAKING: Theme fonts and the `font` of `Label`, `Button`, `LineEdit`, `ProgressBar` & `Modifier.font` are now a `TextureFont` instead of a `BitmapFont`.
    - Migration: a `BitmapFont` is a `TextureFont`, so only declared types need changing.
- BREAKING: The default scene graph theme now uses the bundled Barlow Condensed TTF (`Fonts.defaultRaster`) instead of the bitmap font.
    - Migration: pass `defaultFont = Fonts.defaultNoOutline` to `createDefaultTheme` for the old font.

### Changes

- Add `Context.renderFrame`, `Context.configureSurfaceOnResize` & `Graphics.surfaceColor`.
- Add `sampleCount`, `usage`, `format` & `depthAttachment()` to `EmptyTexture` and `Context.renderTarget` for window
  sized depth, MSAA & HDR targets. `EmptyTexture.resize` does nothing when the size is the same.
- Add `colorAttachment` & a single color attachment `RenderPassDescriptor` constructor.
- Add defaults to `TextureDescriptor`, `ColorTargetState`, `BufferDescriptor` & `RenderPassDepthStencilAttachmentDescriptor`.
- Add `Model.release()` to free the meshes, materials, skins & textures of a loaded glTF model.
- Add cascaded directional shadows with `DirectionalShadowMap` & `ShadowMaterialPipelineProvider`.
- Add `DirectionalShadowMap.cascadeBlend` to blend between shadow cascades.
- Add HDR rendering & tonemapping with `Tonemapper`.
- Add `Bloom` for glowing bright & emissive colors in HDR.
- Add image based lighting & skyboxes with `EnvironmentMap` & `Skybox`.
- Add `VfsFile.readHdrImage()` & `decodeRadianceHdr` for loading Radiance `.hdr` files.
- Add `CommonIndexedMeshBuilder.uvSphere`.
- Add back to front sorting of transparent instances in `ModelBatch`.
- Add MSAA with `ModelBatch.sampleCount`.
- Add support for multiple `ModelBatch.flush()` calls per frame with different cameras & render passes.
- Add `ModelBatch.defaultPipelineProvider`.
- Add depth texture, cube texture & comparison sampler bindings to the shader builder.
- Add `ShaderCodeBuilder.visibility`.
- Add fragment `main` overload with no output.
- Add `skinGroup` param to `Standard.SkinnedVertexShader`.
- Add `Camera.unproject(ndc, result)`.
- Add `Vec3f.lerp` & `MutableVec3f.lerp` as aliases of `mix`.
- Add `TextureFormat.hdr` & `TextureFormat.toSRGB()`.
- Add `RenderPassEncoder.setBindGroup(index, bindGroup, dynamicOffset)` & `Shader.setBindGroup(..., dynamicOffset)`.
- Add `invoke` & `isEmpty` to scene graph signals.
- Add `EngineStats.frame`.
- Add `IntMap`.
- Add `MaterialPipeline.transparent`.
- Add `ShadowsExample`, `MultiPassExample`, `TransparencyExample`, `IBLExample` & `BloomExample`.
- Add `AnimationExample`, `CpuParticlesExample`, `ShapesExample` & `SpriteBatchExample`.
- Add `SceneGraphPlaygroundExample` showing every built-in scene graph UI control.
- Rework examples into `webgpu`, `g2d`, `ui`, `g3d` & `input` packages and remove outdated examples.
- Fix `Vec2f`, `Vec3f`, `Vec4f`, `Quaternion`, `Mat3` & `Mat4` operations returning wrong results when `result` is the
  same object as `this` or `other`.
- Fix `Mat4.set` with translation, rotation & scale dropping the y translation.
- Fix `Mat4.rotate(Mat3)` treating the rotation as a 2D transform.
- Fix `Mat3.invert` failing for negative determinants & `Mat3.scale(..., result)` dropping the translation.
- Fix `Vec4f.sqrDistance` & `Quaternion.sqrDistance` using `z` instead of `w`.
- Fix `MutableVec4f.norm()` returning `NaN` for a zero vector.
- Fix `Quaternion.pitch` returning `NaN` near the poles & `Quaternion` euler getters at the poles.
- Fix `Rect` bezier & quad bounds missing the curve extremes.
- Fix `BresenhamUtils.castThickRay` checking the wrong cell.
- Fix `Color.fromHex` reading the alpha of `#RGBA` from blue & `Color.toHexString` not zero padding.
- Fix `TtfFont` parsing with the wrong byte order: big endian `ByteBuffer` reads now work on JVM & web.
- Fix JVM `ByteBuffer` unaligned short, int & float reads throwing.
- Fix `ShortBuffer.put` with a source offset, `getUByteArray` validation, `getOffset` sign & `removeAt` on full buffers.
- Fix `ByteArray.toIntArray` sign extending bytes, breaking Tiled base64 tile data with flip flags.
- Fix web `ByteBuffer` unsigned reads, `getByteArray`, `putUInt` position & byte order and array offsets in `putUShort` & `putUInt`.
- Remove the web `byteArrayOf(endOffset, startOffset)` that shadowed the standard `byteArrayOf` for two values.
- Fix web gzip decompression hanging on Node.
- Fix array lists with `shouldGrow = false` not throwing when full on web.
- Fix web `IntBuffer` & `ShortBuffer` returning wrong negative values.
- Fix `IndexedByteSequenceStream.hasRemaining` & `iterator` ignoring data in buffers built from arrays.
- Fix web `ByteBuffer.toStream()` reading from `position` instead of the whole buffer.
- Fix `AnimationPlayer` dropping leftover frame time, so a large delta now advances multiple frames.
- Fix `AnimationPlayer.play(animation, duration, queue = true)` restarting the running animation.
- Fix queued `AnimationPlayer.play` calls not starting when nothing is playing.
- Fix `AnimationPlayer` single frame animation `duration` being 0.
- Fix `ModelBatch` leaking material & skin bind groups after their models are released.
- Fix the texture example uploading empty vertex & index buffers.
- Add `IntMap.remove`.
- Add `FlatDrawable` for rounded rectangles with borders that need no art.
- Add `ThemePalette` with `DARK` & `LIGHT` palettes and `palette`, `cornerRadius` & `srgb` to `createDefaultTheme`.
- Add a `theme { }` builder for creating themes.
- Add typed theme scopes for built-in controls, e.g. `theme { button { normal = ...; fontColor = ... } }`.
- Add `Textures.roundedRect` & `Textures.roundedRectCorner`.
- Add `Button.fontColorDisabled` & `Control.hasThemeColor`.
- Add `Fonts.defaultNoOutline`, used by the default theme.
- Add scene graph `Modifier`s, like Jetpack Compose, with a `modifier` parameter on every control builder.
- Add `RowScope` & `ColumnScope` modifiers `weight`, `align`, `fillHeight` & `fillWidth` for row & column children.
- Add a `buttonGroup { }` builder and `ButtonGroup.buttons`, `selected` & `onSelected`.
- Add `StackContainer` & `stack { }` that layers children without a background.
- Add `StackScope` modifiers `align`, `fillWidth` & `fillHeight` for stack, panel container & padded container children.
- Add `ScrollScope` modifiers `fillViewportWidth`, `fillViewportHeight` & `fillViewport` for scroll container children.
- Fix `ScrollContainer` expanded children filling under visible scroll bars.
- Fix `AnimationPlayer` & `Animation.getFrameTime` crashing on animations with no frames.
- Fix looped `AnimationPlayer` hanging on an infinite delta and looping once per frame on a huge delta.
- Fix glTF sparse accessors reading past the sparse `count` and ignoring sparse index & value byte offsets.
- Fix `GlyphLayout` wrapping words that fit on every line after the first.
- Fix `Mat4.getRotation(quaternion)` returning a wrong rotation for scaled matrices.
- Fix `Node3D` global rotation adding quaternions instead of multiplying them.
- Fix `Node3D.globalRotate` rotating around local axes and `globalTranslate` being lost.
- Fix `Node3D.addChild` & `removeChild` keeping the child's old global transform.
- Fix `Node3D.bounds` never including its children's bounds.
- Fix `OpenALAudioContext` crashing on release when there is no audio device.
- Fix `GlyphLayout` not scaling font padding and scaling kerning twice when laid out with a scale.
- Fix `SpriteBatch` allocating every draw call and every sprite, and boxing in `EngineStats.extra` & camera buffer lookups.
- Fix `SpriteBatch.release` not releasing every mesh & texture bind group.
- Fix `LineEdit` text, placeholder & caret not being vertically centered.
- Fix per frame allocations in `VertexView`, `FloatArrayList`, `IntArrayList`, `ShortArrayList` & `DoubleArrayList` iteration, `GlyphLayout`, `ShapeRenderer`, input draining, enum lookups, `Shader` bind group lookups & `Node` update signals.
- Fix the desktop frame loop allocating a coroutine continuation and boxing the delta time for every update callback each frame.
- Fix `ParticleEmitter` rewriting its whole effect every frame.
- Fix `Frustum` checks and `EmptyTexture.depthAttachment` allocating every call.
- Add `SpatialHash` for 2D & 3D point, area, radius & ray queries.
- Add `Ray.intersectBox`, `intersectSphere`, `intersectPlane`, `intersectTriangle`, `pointAt` & `setTransformed`.
- Add `Node3D.intersectRay` with optional triangle tests & `Node3D.globalBounds`.
- Add `Camera.computePickRay` overloads for a `Viewport` & the whole window.
- Add a picking & spatial hash example.
- Fix `0.isPowerOfTwo` returning `true`.
- Add `BakedAnimations` & `BakedAnimationInstance` to draw thousands of animated skinned models in one draw call.
- Add crossfading between clips to `BakedAnimationInstance` with `play(clip, fade = ...)` & `defaultFade`.
- Add 2D & 3D GPU particles with `ParticleEffect`, `ParticleEmitter` & `ParticleRenderer`, simulated in a compute pass.
- Add `ParticleEffect.flat` & `ParticleEmitter` 2D `position` & `rotation` for 2D particles.
- Add 2D & 3D GPU particles examples.
- Add the `GpuParticles2D` scene graph node that draws a `ParticleEmitter` in tree order with a user owned `ParticleRenderer`.
- Add `SceneGraph.onPreRender` for compute work before the graph renders.
- Add `BillboardBatch` to draw camera facing quads, raster & MSDF text, and strips in 3D, with `BillboardMode`.
- Add `Decal` & `DecalRenderer` to project textures onto geometry from the depth buffer.
- Add `ParticleEffect.softness` & a depth texture to `ParticleRenderer.render` for soft particles.
- Add `ParticleEffect.sorted` to sort particles back to front on the GPU when a camera is passed to `ParticleRenderer.simulate`.
- Add `SubEmitter` & `ParticleEmitter.subEmitter` to spawn particles on the GPU when particles die or are born.
- Add dynamic offset `ComputePassEncoder.setBindGroup` overloads.
- Add `Model.play`, `Model.stop` & `Model.defaultFade` to crossfade skinned model animations.
- Add `Animation.loop`, `isFinished` & `onFinished` to play animations once.
- Add `Animation.addEvent` & `Animation.onEvent` to fire events at times in an animation.
- Fix blending of skinned model animations: rotations are normalized and weights below 1 blend with the rest pose.
- Add spatial audio with `AudioClip.playAt`, `Audio.listener` & `AudioAttenuation`.
- Add `AudioClip.setPosition`, `setVolume`, `stop` & `isPlaying` by sound id.
- Fix desktop WAV clips playing their header and 8-bit samples as 16-bit audio.
- `AudioClip.stop()` stops every play of a clip on the web, like desktop.
- Add `PostProcessor` to run a chain of fullscreen `PostEffect`s between internal targets & into a render pass.
- Add `ShaderPostEffect` to write post effects as a WGSL `effect(uv)` function with params.
- Add `FxaaEffect`, `VignetteEffect`, `ColorAdjustEffect` & `ChromaticAberrationEffect`.
- `Tonemapper` is now a `PostEffect`.
- Add `Collision` overlap tests & sweeps between spheres, `Capsule`s, boxes & triangles, with `SweepHit` results.
- Add `Node3D.overlapsSphere`, `overlapsCapsule`, `sweepSphere` & `sweepCapsule` against bounds or triangles.
- Add `SpatialHash.sweepcast` to find the first item a moving shape touches.
- Add `EmptyTexture.depthView` & `EmptyTexture.readOnlyDepthAttachment` to sample depth while testing against it.
- Add multisampled depth support to `DecalRenderer` & soft particles.
- Add `SpriteBatch.depthFormat`, `depthTest`, `depthWrite` & `sampleCount` to draw within 3D & MSAA passes.
- Add `verticalAlign` to `FontCache` & `TextureFontCache` `setText` & `addText`.
- Add `forStep` to loop over a stepped range without allocating.
- Add billboards and decals & soft particles examples.
- Add `Animation.sample(time)` to pose an animation at a time without advancing it.
- Fix copies of a skinned model all drawing at the original's position.
- Add `Context.window` to change the window mode, size & position and to list monitors & video modes.
- Add `onFocusChanged`, `onMinimizedChanged`, `onContentScaleChanged`, `onWindowModeChanged`, `onMonitorsChanged` & `onCloseRequested`.
- Add `Context.frameRateLimit` to cap the frame rate.
- Add `SurfaceCapabilities.presentModes` & `Graphics.presentMode`.
- Add `windowMode` to the JVM app props to start borderless or fullscreen.
- Fix laggy window resizing on Windows and keep drawing while the window is resized.
- Fix surface alpha modes being read with the format count, which logged warnings at startup.
- Fix configuring and rendering to the surface while the window is minimized.
- Add `TtfFont.raster(device, pixelSize)` & `RasterFont` to draw TrueType fonts rasterized at exact pixel sizes.
- Add a per-size `RasterFont` cache to `TtfFont` with `rasterSizeStep`, `maxRasterFonts` & `releaseRasterFonts`.
- Add `GlyphRasterizer` for anti-aliased glyph outline coverage.
- Add `Fonts.defaultTtf` & `Fonts.defaultRaster` with the bundled Barlow Condensed TTF (SIL OFL 1.1, see `FONT_LICENSE`).
- Add `TextureFont`, `TextureFontCache` & `TextureFont.forScale`.
- Add TrueType kerning from the `kern` & `GPOS` tables.
- Add `TtfFont.msdf(device, size)` & `MsdfFont` to draw TrueType fonts from multi-channel signed distance fields at any size, scale or rotation.
- Add `MsdfStyle` for MSDF font weight, outline & glow, with `MsdfFont.withSize` & `MsdfFont.withStyle` sharing glyphs.
- Add `MsdfGenerator` to generate MTSDF glyph fields from glyph outlines.
- Add `TextureFont.shader` & `FontCache.draw(batch, font)` so fonts can draw with their own batch shader.
- Add an MSDF font example.
- Add `Control.pixelScale`; scene graph text now uses the font for the canvas scale and snaps to pixels.
- Fix `TtfFont` metrics missing `lineHeight` and not scaling `capHeight`.
- Fix a theme's `defaultFont` being ignored unless it was the global default theme.
- Fix `LineEdit` & `ProgressBar` not updating their text when the theme changes.
- Fix controls not getting `onThemeChanged` when added to a parent, so `LineEdit` text kept the font from before it was added.
- Fix the desktop surface being configured at the logical size, which blurred everything on macOS & Wayland high DPI screens.
- Fix the web canvas ignoring `devicePixelRatio`; the back buffer now matches the screen and a canvas without a CSS size keeps its size.
- Fix web mouse coordinates being scaled to the canvas buffer instead of logical units.
- `HdpiMode.LOGICAL` now scales the window, sizes & mouse coordinates by the content scale on Windows & X11 like macOS.
- Fix desktop mouse deltas being wrong when mouse coordinates are scaled.
- Fix desktop window sizes being read from freed stack memory, which could corrupt them.
- Fix `setCursorPosition` using the back buffer width for y in `HdpiMode.PIXELS`.
- Fix `RasterFont` drawing a missing glyph box for control characters such as new lines.
- Add `Adapter.info` with the GPU vendor, device, backend & type.
- Add `Context.audio` with `masterVolume`, output devices, `setOutputDevice` & `onAudioDevicesChanged`.
- Desktop audio now follows the system default output device when none is selected.
- Add `TextureBlitter` to draw a texture over a render pass with a chosen filter, such as for render scale.
- Add `CanvasLayer.resolutionScale`; canvas layers in a `CanvasLayerContainer` now render at the screen's pixel scale.
- Add `maxAudioSources` (desktop, default 32) & `maxAudioClipInstances` (web, default 8) app props.
- Desktop audio now creates sources as needed and takes the oldest playing clip's source when full instead of dropping the sound.
- Fix desktop audio being limited to 4 sounds at once.
- Fix audio clips being able to take a playing stream's source.
- Fix containers dropping a re-sort requested while sorting, which left wrapped labels at a stale height.
- `renderTarget()` and `Control.pixelScale` now use the back buffer size, so text is rasterized for high DPI screens.
- Add layout shortcuts: `fillParent`, `centerInParent`, `anchors`, `expand`, `expandWidth`, `expandHeight`, `shrinkBegin`,
  `shrinkCenter`, `shrinkEnd` & `minSize`.
- Add a `margin` to `Control.anchor` & `PaddedContainer.padding(horizontal, vertical)` & `padding(left, top, right, bottom)`.
- Add `spacer()` & `padded()` builders and `text`, `placeholder`, `separation`, `align` & `padding` builder parameters.
- Fix toggle buttons never turning off & toggling on events other than the release.
- Fix `FontCache.tint` corrupting glyph vertices & ignoring changes to a reused color.
- Fix controls keeping theme values cached before being added to a themed parent.
- Fix `ScrollContainer` crashing when its scroll bars change its min size while being created.
- Fix creating a `Theme` requiring internal resources to be loaded.
- Fix the default theme colors looking washed out on sRGB surfaces.
- Fix Tiled text objects failing to decode when fields are left at their defaults.
- Fix glTF textures without a sampler crashing, `extensionsRequired` never being read & material extensions failing to decode.
- Fix `GltfAttribute.COLOR_1` to `COLOR_4` values.
- Fix array lists over allocating on bulk adds, `getOrNull` returning stale data & `subList` reading past the size.
- Fix `TreeMap.values` dropping duplicate values & `truncate(0)` throwing.
- Fix `Animation.getFrame(time)` throwing past the duration & `getFrameTime` using the wrong index.
- Fix `AnimationPlayer` skipping the first frame of queued animations, not resetting the frame timer & restarting play once early.
- Fix `InputCache` analog gamepad buttons staying pressed after release.
- Fix `InputMapController` mode switching without processors, right modifier releases, gamepads past the first & modifier fall through.
- Fix `GestureController` long press not cancelling taps, `maxFlingDuration` blocking flings & velocity averaging.
- Fix `Node.addChild` not removing the child from its previous parent & adding to the same parent corrupting the index.
- Fix nodes & signal slots that remove themselves during update or emit skipping the next sibling.
- Fix `CanvasItem` global position, rotation & scale setters using stale values & reparenting keeping the old transform.
- Fix `CanvasItem.copyFrom` not marking the transform dirty.
- Fix `BoxContainer` spacing hidden children, `PaddedContainer` padding not resetting to 0 & `Range.ratio`.
- Fix `Label` vertical alignment so text centers correctly & wrapped bottom aligned lines stay inside the label.
- Fix `LineEdit` not masking text when `secret` or `secretCharacter` is set after `text`.
- Fix `CpuParticleSimulator` updating & drawing an unallocated particle and never using its last particle.
- Fix `CpuParticleSimulator` keeping the anchor, delay & fade in values of reused particles.
- Fix `NodeList.findFirstNodeOfType` only searching the first child.
- Fix `Control.clearThemeCache` clearing color overrides instead of the color cache.
- Fix `Control` theme caches mixing up values of different theme types.
- Fix `Node.destroy` not clearing the pre/post/fixed update & input signals.
- Fix signals failing to disconnect a node that was renamed.
- Fix `CanvasLayerContainer` min size never shrinking, `shrink` validation & input scaling with multiple layers.
- Fix `MipMapGenerator` leaking bind groups & darkening transparent mip edges.
- Fix the exact sRGB shader conversion switching curves for the whole color instead of per channel.
- Fix `CanvasLayer` render target using a different format than the scene graph batch, crashing on render.
- Fix `Mesh` & `IndexedMesh` GPU buffers being empty after the geometry grows past its initial size.
- Fix `ModelBatch` binding the primitive's material bind group instead of the override material's.
- Fix `ModelBatch.preparePipeline()` not being thread safe.
- Fix material pipeline caching ignoring the color & depth formats.
- Fix `MeshPrimitive.removeInstance` not shifting instance data.
- Fix `PBREnvironment` cluster bounds not updating when the projection changes.
- Fix `PBREnvironment` leaking compute command buffers.
- Fix `ClusterBuffers` work group count rounding down.
- Fix fully rough PBR materials producing single pixel specular highlights on edges.
- Fix `Vec3f.cross` returning the wrong result when `result` is the same vector, e.g. `MutableVec3f.cross` & `Camera.lookAt`.
- Fix web textures ignoring `Extent3D.depth`, breaking array & cube textures like shadow maps & IBL.
- Fix JS input throwing on empty `navigator.getGamepads()` slots.
- Performance: remove per frame allocations from `ModelBatch` & use bulk copies in the JVM `FloatBuffer`.
- Performance: remove per frame allocations from scene graph signals, theme lookups & canvas layer render passes.
- Performance: remove per frame allocations from `SpriteBatch` & `Skybox` dynamic offsets.

## 0.11.0

- BREAKING: Update minimum JDK from 21 to 22. `--enable-preview` is no longer needed.
- Update `wgpu` from `0.19.4.1` to `22.1.0.5`.
- BREAKING: `rect.interescts(left, top, right, bottom)` has been reorder to a more natural way:
  `rect.intersects(left, bottom, right, top)`
- Fix `rect.intersects(rect2)` to pass in correct coordinates.
- Fix indices & vertices being overwritten, when they shouldn't be, when ensuring buffer size inside `Mesh` and
  `IndexedMesh`.
- Fix `JsByteSequenceStream` from attempting to flip the passed in `Buffer` in order to read. It now assumes the buffer
  is in a ready-to-ready state.
- Add new stats to `EngineStats`:
    - `setPipeline` calls per frame
    - `setBindGroup` calls per frame
    - `set*Buffer` calls per frame
- Fix `IndexedMeshGeometry.clearIndices` not resetting the total tracked indices back to 0.

## 0.10.2

### Changes

- Fix `Rect.intersects` to use correct top & bottom coordinate during calculation.
- Fix `InputMapController` bindings are triggered without modifiers when a modifier is pressed.
- Fix jvm `AudioStream` volume not being able to be set to `0`.
- Update `TiledLayer.visible` to be mutable.
- Add support for object within a tile in `Tiled` maps
- Add fetching tile ID by coordinates in `TiledLayer`.
- Fix GamePad button axis strength calculation not using the negative input resulting in buttons not affecting axis
  strength
- Fix `Animation.getFrame(index)` and `Animation.getFrameTime(index)` from being able to go out index bounds.
- Add new `Vfs` subtypes: `UrlVfs` and `LocalVfs`.
    - `Context` now has three `Vfs` types:
        1. `resourcesVfs` for loading from the `resources` directory. This handles loading from fat JARs fine now (fixes
           #275)
        2. `urlVfs` for loading directly from a URL or data URL.
        3. `applicationVfs` for loading files at the root of the application working directory.
- Update internal JVM `readPixmap` to use `stbimage` instead of `ImageIO`
- Fix `IndexedMeshGeometry` index buffer size calculation
- Add `Compression` interface with `CompressionGZIP` implementations for jvmAndroid & js.
- Fix `AssetProvider.fullyLoaded` calculation to take into account the active job
- Update `kotlin` from `2.0.0` to `2.1.0`
- Update `kotlinx.serialization` from `1.7.0` to `1.7.3`
- Update `kotlinx.atomicfu` from `0.24.0` to `0.26.1`
- Update `kotlinx.coroutines` from `1.9.0-RC` to `1.9.0`
- Update `LWJGL` from `3.3.3` to `3.3.4`
- Internal code clean up
- Documentation tweaks and clean up

## 0.10.1

### Changes

- Fix miscalculation for **scene-graph** `Cotnrol.anchor()` for `TOP_*` related layouts.
- Fix `AssetProvider` to asset preparation logic not preparing additional assets after the initial preparation.

## 0.10.0

### Breaking

* Replace all of **OpenGL** with **WebGPU**. The overall API is mostly the same, save for the specifics of having to use
  WebGPU. These changes are too large to fit in a changelog but can be checked out on the documentation and migrated.
    * Much of the API under `graphics.*` has changed but stayed relatively the same. E.g. `SpriteBatch` contains the
      same `begin() -> draw() -> end()` flow but requires WebGPU specific classes.
    * `graphics.gl.*` classes replaced with `graphics.webgpu.*`
* Remove the Android target until a generator can be created for the WGPU natives for JNI (Future update).
* The module group id, for defining in dependencies, has been changed from `com.lehaine.littlekt` to `com.littlekt`.
* The **scene-graph** module has been extracted into its own package and will explicitly be defined in your
  dependencies: `com.littlekt:scene-graph`
* Remove `FrameBufferNode` and related UI classes. Use `CanvasLayerContainer` and `CanvasLayer` for FBO related
  purposes.
* Remove `FrameBuffer` class. WebGPUs `RenderPass` is essentially a Framebuffer / Render target.
* Remove `GlslGenerator` and all related classes. Use `WGSL` for your shader needs, either by loading them from a file
  or directly in a string.
* Remove `vSync` and `backgroundColor` configuration options.
* Remove `Game<T>` and `Scene<T>` classes as they aren't in scope of the framework.
* Rename `Disposable` to be `Releasable` as well as `dispose()` to `release()`.
* Remove `FitViewport` and `FillViewport` as they don't work with the current viewport limitations WebGPU imposes.
  WebGPU doesn't allow out-of-bounds viewports which causes a fatal error. There is no workaround without getting clever
  with shaders.
* Update `TextureSlice.originalWidth/Height` & `TextureSlice.packedWidth/Height` to `actualWidth/Height`
  and `trimmedWidth/Height`, respecitively.

### Changes

* Add new `wgpu-ffm` module.
* Add new `wgpu-natives` module.
* Add new `SpriteCache` renderer.
* Update Kotlin to `2.0.0`
* Update `Kotlin.coroutines` to `1.9.0-RC`
* Update `Kotlin.atomicfu` to `0.24.0`
* Update `Kotlinx.serialization` to `1.7.0`
* Update `Kotlinx.html` to `0.11.0`
* Add documentation to most of the framework.
* Dozens of other minor misc. changes all across the framework.

### Fixes

* Dozens of fixes related to the **scene-graph**:
    * Layout miscalculations
    * Optimizations
    * Scrolling fixes
    * Scissor fixes
* Fix LDtk tilemap rendering issues
* Fix Tiled tilemap rendering issues
* Dozens of other minor misc. fixes all across the framework.

## 0.9.0

### Breaking

* `ShaderProgram.getAttrib()` can now return a `-1` instead of throwing an `IllegalStateException` if the attribute name
  doesn't exist.
* `ShaderProgram.getUniformLocation` can now return a `null` instead of the `UniformLocation` if the uniform name
  doesn't exist.
* Update JVM target to 17 from 11.

### Changes

* Add WASM as an official platform target.
* Update `FrameBuffer` to allow for multiple texture attachments to be used.
* Remove nest-ability from `FrameBuffer` due to poor performance with multiple calls to get currently bound frame
  buffer.
    * `FrameBuffer.end()` will now bind to the default frame buffer instead with optional viewport position and size
      parameters.
* Update `GLSlGenerator` to support `gl_FragData[]`.
* Update `GL` with new `drawBuffer` and `clearBuffer[fuiv]` functions.
* Update `GL` with new `getActiveAttrib` and `getActiveUniform` related functions.
* Optimize `WebGL` to prevent creating a new array on certain `GL` calls.
* Update `ShaderProgram` to handle finding and setting active uniforms and attributes instead relying on
  the `ShaderParameter` to do so.
* Update `AGP` to `8.2.0`.
* Update Kotlin to `1.9.23`.
* Update `kotlinx-coroutines` to `1.8.0`.
* Update Dokka gradle plugin to `1.9.20`.

### Fixes

* Fix `InputQueueProcessor` to clear events pool even when no `InputProcessor` exists.
* Fix `SpriteBatch` default size to be back to 1000 sprites instead of 8191 sprites.
    * This makes it consistent with `TextureArraySpriteBatch` as well as increases performance if using the default size
      and using less than 8191 sprites.

## 0.8.1

### Changes

* Remove remaining 3D spatial graphic classes that were accidentally left over from `0.8.0`.
* Update LDtk to handle changes up to LDtk `1.5.3`.
* Update Kotlin to `1.9.21`.
* Update `Kotlinx.coroutines` to `1.8.0-RC2`.
* Update `Kotlinx.atomicfu` to `0.23.1`.
* Update `Kotlinx.serialization` to `1.6.2`.
* Update Dokka gradle plugin to `1.9.10`.

### Fixes

* Fix `NoSuchElementException` being thrown when testing touch input in browsers simulated device-mode.

## 0.8.0

### Breaking

* Removed all experimental GLTF and 3D rendering graphics.

### Changes

* Update Kotlin to `1.9.10`.
* Update `Kotlinx.coroutines` to `1.7.3`.
* Update `Kotlinx.atomicfu` to `0.22.0`.
* Update `Kotlinx.serialization` to `1.6.0`.
* Update `LWJGL` to `3.3.3`.
* Update Android Gradle plugin to `7.3.1`.
* Update Gradle Version (gver) plugin to `0.48.0`.
* Update Dokka gradle plugin to `1.9.0`.

### Fixes

* Fix `Button` label not calculating layout correctly when adding directly to a `Control` node.

## v0.7.0

### Changes

* Update Kotlin to `1.8.20`.
* Update `FrameBuffer` class is now `open`.
* Add new `forEachTileInView` to `LdtkLayer` to iterate over tiles current in the view bounds without rendering.
* **Breaking**: Move `BlendMode` and `DepthStencilMode` out of the `graph` package and into the `graphics.utils`.
* Add new `setBlendFunction(blendMode)` to `Batch`.
* **Breaking**: update `createShader` to return the type of vertex and fragment shaders instead of the super class.
* Add `FrameBuffer.use` extension similar to `Batch.use`.
* **Breaking**: `Shader.parameters` are now to be used with a `LinkedHashSet` instead of
  a `MutableList()`. `mutableListOf(param1, param2) -> linkedSetOf(param1, param2)`.
* **Breaking**: Update `Shader.parameters` to grab parameters by variable name instead of
  index. `parameters[0] -> parameters["u_texture"]`
* **Breaking**: `GlslGenerator.texture2D`, `GlslGenerator.shadow2D`, and `GlslGenerator.texture` now returns a
  constructor delegate instead of a literal. `val color = texture2D(...) -> val color by texture2D(...)`

### Fixes

* Fix `TextureArraySpriteBatch.draw(spriteVertices)` to manually increase `Mesh.geometry.numVertices` to prevent data
  from being overwritten with `geometry.addVertex`.
* Fix `TextureArraySpriteBatch` to use the correct `VertexAttribute` for 2D positions.
* Fix `TextureArraySpriteBatch.maxVertices` calculation.
* Fix `LDtkLayer` rendering to calculate the correct maximum cells in both x & y axes.
* Fix `SceneGraph` to set the correct blend equation off a material `BlendMode`.
* Fix `GlslGenerator` not removing unused definitions from functions.
* Fix `Tiled` row & column calculations & iso transform to use correct view bound points.
* Fix `GlslGenerator.For` not using `GLInt` value directly
* Fix `GlslGenerator.atan` to use correct parameters (was only allowing one parameter to be passed in)
* Fix `InputMapController.addBinding` to check for key modifiers for `down()`, `pressed()`, and `released()` functions

## v0.6.3

* Fix an issue with `Button` not calculating label sizing when added after scene creation.

## v0.6.2

This contains only a single change related to the `GLSLGenerator`.

* Update `GLSLGenerator` uniform delegates to only add to the `Shader.paremeters` only when has its value used in the
  source. Due to some static conditions some uniforms may not be used while still being defined in the `paramters` list.
  When creating a `ShaderProgram` with WebGL, it would throw shader compilation error due to not finding in the glsl
  source. This was preventing a `SceneGraph` from being rendered on the Web due to the default 3D model shader.

## v0.6.1

This contains fixes for Mac support.

### Fixes

* Add new HdpiMode for JVM platforms. Setting to HdpiMode.PIXELS will allow correct display on Macs with retina
  displays.
* Update GlVersion to handle comparisons of versions correctly. This fixes issues in the `GlslGenerator`.
* Update `LjwglGL` to only use the extension framebuffer and renderbuffer calls if the OpenGL version is `< 3`.
* Fix shader compilation errors on Macs.

## v0.6.0

This version is full of breaking changes, mainly to mesh creation and handling, to make way for adding some basic 3d
related graphics and handling.

### Highlights

* Basic 3D support **This is experimental and not really meant to be used in a real game yet**:
    * Adds a few new nodes to the `SceneGraph` to handle rendering 3D meshes and models:
        * `Node3D`, `VisualInstance`, `Model`, and `Camera3D`.
    * Extremely basic lighting (this will improve in the future).
    * Skeletal animation.
    * glTF loading and basic material rendering: `resourceVfs["myModel.glb"].readGltfModel()`.
    * New `PerspectiveCamera` class.
* New `MeshGeometry` class. Replaces the old `MeshBatcher` but doesn't require to make a new `Mesh` instance to create
  the vertices. An instance can be passed into a `Mesh` for it to use.
* New `MeshBuilder` class that uses the new `MeshGeometry` class to help facilitate generating meshes and vertices.
* Various GLSL generator improvements and optimizations
    * Declare and set value of variable in line.
    * 3.3 layout locations support.
    * Add new `predicate` option when declaring an `attribute` or `varying` for conditional shaders.
* `Vec4` updates to handle `Quaternion` related math

### Breaking

* Update `BaseButton.buttonGroup` to be private and added a new `setButtonGroup(group)` function to handle setting
  button groups.

  #### Migration:
  **Previous:**
  ```kotlin
  val myButtonGroup = ButtonGroup()
  button {
    buttonGroup = myButtonGroup
    buttonGroup.buttons += this
  }
  ```
  **New**:
  ```kotlin
  val myButtonGroup = ButtonGroup()
  button {
    setButtonGroup(myButtonGroup)
  }
  ```

* Move all 2D graphic related items to new subpackage call `g2d`. To migrate: append `.g2d` to all imports using any 2D
  related class.
* Mesh changes:
    * Removed `MeshBatcher` and replaced with separate `MeshGeometry`.
    * If you are using a `Mesh` instance that was using the batcher and making use of `Mesh.addVertex` do the following:
        * Previously: `mesh.addVertex { ... }`. New: `mesh.geometry.addVertex { ... }`
    * Removed `useBatcher` in favor of using `MeshGeometry` to create a `Mesh` without binding it.
* `SceneGraph.showDebugInfo` is no longer able to be changed. To request debug rendering use the
  new `SceneGraph.requestShowDebugInfo`. The reason for this change was the `showDebugInfo` was taking effect
  immediately and throwing exceptions due to the internal `Batch` not being ready to render with `ShapeRenderer` and
  such. The request will take into effect after the current frame finishes rendering. `SceneGraph.showDebugInfo` will
  contain the true value of debug rendering.

### Changes

* Fix `BaseButton` `pressed` & `disabled` properties incorrectly comparing new value with a wrong value affecting toggle
  buttons.
* Update `NodeList` to handle `Node.updateInterval` values less than `1`. Anything less than `1` will now not update
  itself or its children.
* Add `useOriginalSize` option to `TextureRect` node to allow positioning the `TextureSlice` based off the original size
  before packing and trimming.
* Fix `SceneGraph` touch focuses not being cleared after a `TOUCH_UP` event being fired resulting in thousands of
  elements in the list.
* Fix `SceneGraph` to fire the correct `MOUSE_EXIT` input event with pointers last over an input control.
* Update `Control.hasPoint` to handle rotated control nodes
* Fix `CanvasItem.toLocal` and `CanvasItem.toGlobal` to use its respective matrices for calculation of the coordinates.
* Fix `Control.hit` not handling rotated nodes in its calculation
* Update all checks of `rotation == Angle.ZERO` to use a normalized angle and fuzzy zero checking. This results in
  angles of `360` degrees to satisfy the condition.
* Fix `TOUCH_UP` event not being sent to `input` & `unhandledInput` functions when not clicking on a `Control` node.
* Fix multiple calls to `debugRender` in the `SceneGraph` when using any nested `CanvasLayer`.
* Fix `FrameBufferNode` not propagating debug render calls to its children.
* Add new `InputEvent.canvasX` and `InputEvent.canvasY` to get coordinates of the event in the `CanvasItem.canvas`
  coordinates. This is useful when nesting `Canvas` nodes.
* Update existing `Control` nodes that use `uiInput` to check against new `InputEvent.canvasX` and `InputEvent.canvasY`
  coordinates.
* Fix `GlyphLayout` not calculating glyph advances properly resulting in incorrect wrapping calculations
* Fix when a `Control` node should calculate its minimum size. This fixes issues with labels not using the correct
  layout height.
* Add `getOrNull(Int)` to all variants of `ArrayList` data structure.

### Libraries

* Update `kotlin` to `1.8.10`.
* Update `kotlinx.serialization` to `1.5.0-RC`.
* Update `kotlinx.atomicfu` to `0.19.0`.

## v0.5.3

### Changes

* Fix `NodeList` not handling removing children correctly, missing `onDestroy` calls and not removing every child.

## v0.5.2

### Changes

* Fix `NodeList` not adding newly added nodes to the internal `sortedNodeList` preventing nodes from being rendered.

## v0.5.1

### Breaking

* Update `EmptyDrawable` to be an immutable singleton object instead of a class. Any attempted changes to this will
  throw an exception.
    * Migration: `val drawable = EmptyDrawable()` to `val drawable = createEmptyDrawable()`
      or `val drawable = EmptyDrawable`

### Changes

* Update `ScrollContainer` vertical scrollbar to extend the entire height of the container.
* Update `ScrollContainer` add new `Drawable` properties that can be overridden.
* Update `Scrollbar` add new `Drawable` properties that can be overridden.
* Fix `Scrollbar` grabber height and position not fully reaching the correct position at the end of the scrollbar.

* Adds new child tree positioning methods. NodeList updated to use just an array list to handle the indexing as the
  multiple collections were not able to handle the movement changes.
    * `sendChildToTop()` - sends child to top of parent tree
    * `sendChildAtToTop()` - sends child at index to top of parent tree
    * `sendChildToBottom()` - sends child to bottom of parent tree
    * `sendChildAtToBottom()` - sends child at index to bottom of parent tree
    * `addChildAt()` - adds new child to parent node at specified index
    * `swapChildren()` - swap child positions in the parent tree
    * `swapChildrenAt()` - swap children node positions at indices in the paren tree

## v.0.5.0

### Highlights

* Add `ScrollContainer`, `VScrollBar`, and `HScrollBar` control nodes for scroll handling
* Add automatic caching of `Control` theme values when first grabbing the theme value.
    * **For Example**: `getThemeDrawable()` will return a result and then is cached in the `drawableCache` map. Any
      subsequent calls to `getThemeDrawable()` will first check in the `drawableOverrides` and then in
      the `drawableCache` map and return a result if it exists.
    * When a theme owners theme changes, the theme owners and its child control nodes will all have their caches
      cleared.
* Add an experimental API for rendering scalable TrueType Fonts (TTF) called `VectorFont`. A sample `VectorFontTest`
  exists for usage.
* Add a `GestureProcessor` interface with a `GestureController` input processor to handle gesture detection and
  callbacks. Comes with a `GestureProcessorBuilder` class for easy callback creation. A helper
  extension `Input.gestureController` to easily create and add the gesture controller as an input processor to the
  input.
* Update default theme colors and tweak default UI assets to be slightly more presentable.
* Add `column` and `row` DSL aliases for `VBoxContainer` and `HBoxContainer` containers.

### Breaking

* `Context.onRender`, `Context.onPostRender`, `Context.onPostRunnable`, and `Context.onResize` are now non-suspending.
  This fixed issues with the
  Android and Web platforms from creating unneeded coroutines every frame. Wrap any suspending calls called within these
  callbacks in a coroutine, `KtScope.launch { }`, or check if the suspending function can be made non-suspending.

### New

* add: `EmptyDrawable` to handle drawables that don't need drawn.
* add: Additional vec3 `CanvasLayer.canvasToScreen` methods.
* add: two new size properties to `NinePatch`: `totalWidth` & `totalHeight`.
* add: new `Textures.transparent` 1x1 transparent pixel texture slice.
* add: `MutableVec2f.mul(Mat4)` implementation.
* add: `Node.moveChild(child, index)` method to handle moving a child to different index in the tree.
* add: `SceneGraph` now propagates scroll input to control nodes that the mouse is over.
* add: `allowGreater` & `allowLesser` flags to `Range` node to allow values pass the min & max values.

### Changes

* fix: `SceneGraph` sometimes adding handled input to the unhandled input queue.
* update: `Theme.FALLBACK_DRAWABLE` is not an `EmptyDrawable` instead of a white `TextureSliceDrawable`.
* update: `Control` now checks to ensure node is `visible` before returning successfully in the `hit` test.
* update: `NinePatchDrawable` `minWidth` and `minHeight` calculations to use the new `NinePatch.totalWidth`
  and `NinePatch.totalHeight` properties.
* fix: `PanelContainer` not fitting children nodes to the correct positions.
* update: default UI asset pngs.
* update: `Label` default `mouseFilter` is now `IGNORE`.
* update: `Control.setAnchor` to be public.
* fix: `Dispatchers` coroutines attempting to resume an already cancelled continuation.
* fix: Android input not properly detecting the correct touch event action when touching with the 2 or more pointers.
* fix: LWJGL & JS input from not properly outputting the correct `Pointer` on `touchDragged` when using any pointer but
  the left mouse button.
* fix: `FontCache` not resetting its current tint when calling `clear()`.
* fix: `Label` bottom vertical alignment calculation not being correct.
* fix: `Label` horizontal alignment calculations not being correct.
* fix: `Label` not taking into account the correct minimum size when using `ellipsis`.
* fix: `Button` horizontal alignment calculations not being correct.
* fix: `Button` not taking into account the correct minimum size when using `ellipsis`.
* fix: `ProgressBar` percentage font positioning to be more centered.
* update: `ProgressBar` to only measure font when value changes.

## v.0.4.0

### Highlights

* `SceneGraph` nodes now allow for custom sort options when updating lists. This allows to render nodes based on the
  sort while keeping the update order.
* `SceneGraph`: New `ySort` option added to `Node2D` to allow y-sorting rendering.
* `SceneGraph` will now handle debug rendering as well as `Control` nodes to render it's bounds when rendering to help
  UI positioning.
* `JVM`: Added `arm64` dependencies for LWJGL.

### Breaking

* Add `ShapeRenderer` to `SceneGraph` and `Node` render methods. This includes `preRender`, `render`, `postRender`
  and `debugRender` as well as all the `Node` rendering signals.

  #### Migration:

  Before:

  **DSL:**

    ```kotlin
    node {
        onRender += { batch, camera ->
            // render logic
        }
    }
    ```

  **Extending a Node:**

    ```kotlin
    override fun render(batch: Batch, camera: Camera) {
        // render logic
    }
    ```

  New:

  **DSL:**

    ```kotlin
    node {
        onRender += { batch, camera, shapeRenderer ->
            // render logic
        }
    }
    ```

  **Extending a Node:**

    ```kotlin
    override fun render(batch: Batch, camera: Camera, shapeRenderer: ShapeRenderer) {
        // render logic
    }
    ```

### New

* add: `Camera.boundsInFrustum` implementation.
* add: New implementation of `AnimationPlayer.start()` that will restart the current running animation to the first
  frame. `AnimationPlayer.resume()` provides the old functionality of `AnimationPlayer.start()`
* add: `AnimationPlayer.restart()` alias for `AnimationPlayer.start()`.
* add: `Experimental` annotation that requires opt-in.

### Changes

* fix: add missing `contract` call for `vBoxContainer`.
* fix: JVM - add a `isMac` check before attempting to set window icon.
* fix: Texture Packer Plugin - All LWJGL dependencies are now removed from the plugin.
* update: Refactor `AnimationPlayer.start()` to `AnimationPlayer.resume()`.
* update: `AnimationPlayer` restarts the last frame time back to zero when stopping an animation.
* update: `GpuFont` is now marked as `Experimental`.
* update Android compile & target versions to 33.
* update `AssetProviderer` to use an `ArrayList` instead of a `MutableList` to fix iterating through assets to prepare.

## v0.3.2

### Bugs

* fix: Infix function `ife` from using the incorrect `isFuzzyEquals` method resulting in incorrect values.

## v0.3.1

### Changes

* update: `Viewport.camera` to be mutable.
* update: all existing `Viewport` subtype classes to receive a constructor paramter for a `Camera`.

## v0.3.0

### Highlights

**For the full log see below.**

* New `SceneGraph` nodes to handle different viewports, frame buffers, and materials (shaders, blend modes,
  depth/stencil modes).
* New input and unhandled input handling inside a `SceneGraph`.
* New lifecycle methods added to Nodes in a `SceneGraph`: `preUpdate()`, `postUpdate()` and `fixedUpdate()`.
* Major optimizations and clean up of the `SceneGraph` in general.
* `Camera` & `Viewport` relationship refactoring to make more sense. See full changelog for more info.
* `AnimationPlayer` playback clean up and add few additional playback methods
* New optional `AnimationStateMachine` within `AnimationPlayer`.
* New shape, lines, and path drawing class `ShapeRenderer`.

### Breaking

* refactor `Viewport` to contain an internal `Camera` and remove `Viewport` from `Camera`.

  #### Migration:

  Before:

    ```kotlin
    val viewport = ExtendViewport(480, 270)
    val camera = OrthographicCamrea().apply {
        this.viewport = viewport
    }
    ```

  New:

    ```kotlin
    val viewport = ExtendViewport(480, 270)
    val camera = viewport.camera
    ```

* remove `SceneGraph.viewport: Viewport` and `SceneGraph.camera` and replaced with the `ViewportCanvasLayer` node.

  #### Migration:

  Before:

    ```kotlin
    val viewport: Viewport = graph.viewport
    val camera: Camera = graph.camera
    ```

  After:

    ```kotlin
    val viewport: Viewport = graph.sceneCanvas.viewport
    val camera: Camera = -graph.sceneCanvas.canvasCamera
    ```
* update `SceneGraph.initialize()` to be **suspending**.
* update `SceneGraph.Node.initialize()` to be **suspending**.
* rename `Node2D.toWorld` functions to `toGlobal`.
* update `Vec2f.rotate` to use `Angle` instead of a float.

  #### Migration:

  Before:

    ```kotlin
    val vec = MutableVec2f()
    val angle: Angle = 45.degrees
    vec.rotate(angle.degrees)
    ```

  After:

    ```kotlin
    val vec = MutableVec2f()
    val angle: Angle = 45.degrees
    vec.rotate(angle)
    ```

### New

* add: list of catching keys to prevent default platform functionality from performing on key events
* add: `loadSuspending` to `AssetProvider` to load assets as a suspending function instead loading inside a coroutine
* add: `onDestroy` open function and `onDestroy` signal to `Node` when `destroy()` is invoked.
* add: contracts to `SceneGraph` DSL to allow usage of assigning objects to `val` outside of it.
* add: contract to `AssetProvider.prepare()` to allow usage of assigning objects to `val` outside of it.
* add: `CanvasItem` node as the base node for 2D transformations in the `SceneGraph`. `Node2D` now inherits directly
  from this node.
* add: `CanvasLayer` node that creates a separate `OrthographicCamera` for rendering instead of inheriting the base
  camera from the `SceneGraph`. For example: When rendering certain nodes at a low resolution using a `Viewport` to
  render UI at a higher resolution. This contains an instance to a `Viewport` but isn't used directly to render
  children. A new node called `ViewportCanvasLayer` can be used to render children nodes with a separate viewport.
* add: `ViewportCanvasLayer` to use separate `Viewport` to render children nodes in a `SceneGraph`.
* add: `FrameBufferNode` which is a `CanvasLayer` to allow rendering children nodes directly to a `FrameBuffer`.
  The `FrameBuffer` texture is then available to be rendered in a separate node.
* add: `FrameBufferContainer` control node which can be used to help render a `FrameBufferNode`.
* add: `zoom`, `near`, and `far` properties to `Camera2D` which will be used to set the `CanvasLayer.canvasCamera`
  properties before rendering.
* add: `scale` property to the `render` method of `LDtk` and `Tiled` tile maps.
* add: `tmod` and `targetFPS` properties to `SceneGraph` to be used as another way to handle frame independent
  movements.
* add: **three** new lifecycle calls to a `Node`: `onPreUpdate`, `onPostUpdate`, and `onFixedUpdate` as well as their
  respective `Signal` types. The `onFixedUpdate` comes with a few more properties to handle changing the fixed time step
  and as well as an interpolating ratio.
    * `SceneGraph.fixedTimesPerSecond`: can be used to set the amount of times `onFixedUpdate` is call per second
    * `SceneGraph.fixedProgressionRatio`: is an interpolation ratio that can be used to render nodes that
      use `onFixedUpdate` for movement / physics.
* add: `input` and `unhandledInput` callbacks to all `Node`.
    * `input`: is called whenever there is an `InputEvent` generated and is propagated up the node tree until a node
      consumes it.
    * `unhandledInput`: is called when an `InputEvent` isn't consumed by `input` or the UI.
* add: `resizable`, `maximize`, and `windowPosition` configuration parameters to JVM.
* add: `ppu` and `ppuInv` properties to `SceneGraph` and `Node` that allow setting the **Pixels per Unit** which is used
  for rendering.
* add: `Material` class and property to `CanvasItem` that can be used to set and change shaders, blend modes, and
  depth/stencil modes.
* add: `AnimationState` optional state machine stack that can be to register animation states that will be played based
  on a predicate.
* add: `CropType` options to `TexturePacker`: `NONE`, `FLUSH_POSITION`, and `KEEP_POSITION`.
* add: `ShapeRenderer` class to handle drawing shapes, lines, and paths using a `Batch` instance and a `TextureSlice`.

### Changes

* update: `SceneGraph` methods `resize()`, `render()`, and `initialize()` as `open`.
* update: `AnimationPlayer` to handle the way animations are queued and played back based on a stack.

### Bugs:

* fix: clearing signals of all existing nodes when destroyed.
* fix: `LDtk` auto tile maps now only loop through tiles within the view bounds instead of all the tiles.

## v0.2.0

### New

* add: Full **Android** support.
* add: `MutableTextureAtlas` class to combine existing `TextureAtlas`, `Texture`, and `TextureSlice` types into a
  single `TextureAtlas`.
* update:`vfsFile.readBitmapFont()` loader to allow passing in a list of existing `TextureSlice`, such as from
  a `TextureAtlas`.
* update: `core` now includes `tools` as an **api** vs just **implementation. Required for the new `MutableTextureAtlas`
  class.
* JVM config: add `backgroundColor` option for initially setting background color.
* JS config: add `backgroundColor` option for initially setting background color.
* add: `Batch` interface.
* update: `SpriteBatch` to use new interface.
* update: all references to `SpriteBatch` with `Batch`.
* add: New batch implementation called `TextureArraySpriteBatch` that uses texture arrays to render multiple textures as
  a single draw call (GL 3+).
* add: new helper methods for projecting / un-projecting coordinates on a `Camera`.
* update: `GLVersion` to handle parsing version for **OpenGL ES**.
* update: `Pointer` enum to support more than **3** pointers / touches (due to Android support).
* update: `Pointer` with an `index` parameter for determine the actual index of the pointer / touch.
* update: `Input` with new `vibrate()` and `cancelVibrate()` methods (Android support).
* update `GLSLGenerator` to handle ES versions for mobile platforms.
* **BREAKING**: remove: `getColorHex` and `getColorInt` methods from `LDtkIntGridLayer`.
* add: `getColor()` that returns a new `Color` instance to `LDtkIntGridLayer`.
* add: `truncate` string to `Font`, `FontCache` and `GlyphLayout`.
* add: ability to focus `Control` nodes and cycle through them with keyboard.
* add: `onFocus` and `onFocusLost` methods to `Control`
* **BREAKING**: move most UI enum classes to the specific Node class such as `SizeFlag`, `StretchMode`,
  and `AnchorLayout`
* update: `SceneGraph` to trigger ui input events for keyboard
* update: `BaseButton` to allow for triggering press signal with keyboard
* update `Button` with new _focus_ theme variable drawable
* add: `LineEdit` control for editing single lines of text.
* add: `Clipboard` support
* add: showing/hiding soft keyboard for Android
* **BREAKING**: rename `InputMultiplexer` to `InputMapController`
* add: new `InputMapProcessor` interface with `onAction` callbacks used with `InputMapController`
* update: `InputMapController` to handle `Pointer` types as a binding
* update: `InputMapController` to handle key modifiers in a binding (SHIFT, CTRL, and ALT)
* update: `SceneGraph` to use an `InputMapController` and input actions
* update: `SceneGraph` focus key binds to use action bindings
* add: helper methods to set default UI input action bindings to for `SceneGraph`
* add: `justTouched` and `touchJustReleased` methods to `Input`
* **BREAKING**: rename `onKeyTyped` to `onCharType`.
* add: new `onKeyRepeat` method to `InputProcessor`
* add: support for `KEY_REPEAT` event in `SceneGraph`
* **BREAKING**: move `StretchMode` into `TextureRect` class.
* add: `TILE` stretch mode implementation to `TextureRect`
* add: `TextureProgress` control node
* update: `NinePatch` to support setting source rectangle
* **BREAKING**: update: `NinePatchRect` control node to use a `TextureSlice` vs using a `NinePatch` directly.
* **BREAKING**: update `Scene` to use scoped lifecycle methods with `Context`
* **BREAKING**: update `Scene` to no longer inherit from `AssetProvider`
* update: `Game` with `vfs` and `clipboard` properties
* add: a return value to `Context` callback methods (`onRender`, `onPostRender`, `onResize`, `onDispose`
  , `onPostRunnable`) that can be invoked once to remove the callback from being invoked.
* add: new `SizeFlag` value of `NONE` which is the same as creating a `SizeFlag(0)`
* add: a new parameter to the `resize` method of a `SceneGraph` to allow centering of the camera if `true`.
* update: `Context` callbacks (`onRender`, `onPosRender`, `onResize`, `onDispose`, and `postRunnable`) to return
  a `RemoveContextCallback` lambda that can be invoked to remove itself from being called by the `Context`.
* update: the `resize()` method in a `SceneGraph` to allow optional centering of camera.
* update: **LDtk** version support to `1.0.0 beta3`
* **BREAKING**: remove `readLDtkLevel` from `VfsLoaders`.
* **BREAKING**: refactor `readLDtkMap` to `readLDtkMapLoader`. This now returns the `LDtkMapLoader` which then can be
  used to call `loadMap()` and `loadLevel()`.
* **BREAKING**: remove `LDtkWorld` and `LDtkLevel` from `AssetProvider` default loaders
* add: Passing in optional `TextureAtlas` when reading an `LDtkMapLoader`. Requires preloading tileset textures in order
  to benefit from it.
* add: **Tiled** map support. Includes, **orthographic**, **isometric**, and **staggered** map rendering support.
* update: `Rect` class is now **open**.
* add: `extrude`, `bleed` and `bleedIterations` to `TexturePacker` to prevent atlas bleeding and prevent filtering
  artifacts when RGB values are sampled for transparent pixels.
* add `TexMinFilter` and `TexMagFilter` constructor params to `FrameBuffer`

### Bugs:

* fix: remove clearing color buffer in `LwjglContext`.
* fix: `PathInfo` to handle `./`.
* fix: `InputQueueProcessor` from triggering any subsequent input processors if the input has been handled
* fix: `InputQueueProcessor` not correctly resetting internal input events to be reused.
* fix: `Pool` from freeing an allocated object when using a callback.
* fix: `TextureSlice` using incorrect UV coordinates for a 1x1 slice
* fix: LWJGL input not resetting the last char when typing
* fix: `TextureRect` not actually using the specified width and height for stretching
* fix: `SceneGraph` focusing a `Control` node that wasn't enabled
* fix: `Node` not updating children nodes when `enable` value was changed.
* fix: `Button` sometimes not calculating text size resulting in misplaced text
* fix: `Label` sometimes not calculating text size resulting in misplaced text
* fix: `GlyphLayoutRun` not correctly calculating next glyph `advance` value.
* fix: `Button` text width calculations due to `GlyphLayoutRun` glyph `advance` fix
* fix: `LWJGL` application defaulting to graphic cards `vSync` setting when `vSync` was set to false. It now will
  properly turn off `vSync`.
* fix: `AnimationPlayer` not able to restart a current animation by using `stop()` and then `play()` without having to
  swap animations.

### Upgrades:

* `Kotlin` from `1.6.0` to `1.6.10`
* `LWJGL` from `3.2.3` to `3.3.0`
* `kotlinx-coroutines` from `1.6.0-RC` to `1.6.0-native-mt`
* `kotlinx-serialization` from `1.3.1` to `1.3.2`

## v0.1.0

* Add **JVM** support
* Add **JS** support
* Add **SceneGraph** with **Node** and **Node2D** implementations
* Add **UI** built on top of **SceneGraph**
    * **Controls**:
        * Button
        * Label
        * Panel
        * TextureRect
        * NinePatchRect
        * ProgressBar
    * **Containers**:
        * VBoxContainer and HBoxContainer
        * PaddedContainer
        * PanelContainer
        * CenterContainer
* Add **Virtual File System**
* Add **Shader** support
* Add **GLSL Generator** for building shaders with Kotlin
* Add **Texture Atlas** support
* Add **Bitmap Font** support
* Add **Audio** streaming support
* Add **Audio** clips support
* Add **math** module
    * Vectors
    * Matrices
    * Angles
    * Point
    * Bresenham
* Add sprite batching
* Add **Scene** class
* Add **Game** class for managing scenes
* Add **Asset provider** class to help load and prepare assets asynchronously
* Add **App** and **Engine** stats
* Add coroutine and async support and utilities
* Add **LDtk** tilemap support
* Add **TTF** file font parsing and loading
* Add **GPU font** rendering
* Add bin packer **max rects** algorithm
* Add texture packer tool
* Add **Input** processing with mouse, keyboard, and gamepad
* A **Camera** and **Viewport** support
* Add **Logger**
* Add **Frame buffer objects** support
* Add **Particles** support
* Add **Animation** support
* Add **Color** class
