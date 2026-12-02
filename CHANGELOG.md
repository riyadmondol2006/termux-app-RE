# Changelog

All notable changes to Termux RE are documented here. Versions follow the
[major.minor.patch](https://semver.org/) format and are tagged as `v<version>`; releases are
published from tags by the [Build workflow](.github/workflows/build.yml), see
[Releases](README.md#releases) in the README.

## 1.1.3 - 2026-12-02

A stability release with 45 fixes across the terminal, file operations, Git/SSH integration,
package management and app updates, found mostly in code review of the 1.1.x features.

### Terminal view

- **Fixed a crash while selecting text** (`order does not contain a valid category.`): the
  floating text selection toolbar was built with the *MORE* action using `Integer.MAX_VALUE` as
  its menu order. Android packs a menu category into the upper 16 bits of an item's order and
  `0x7FFF` is not a valid category, so building the toolbar threw an
  `IllegalArgumentException` on the main thread and crashed the app on every long-press text
  selection on Android 16. The order is now `Short.MAX_VALUE`, which keeps *MORE* last while
  having the valid `Menu.NONE` category.
- Fixed a shared session keeping the floating terminal's size.
- Fixed the other pane of the split screen showing the background of the focused session.
- Fixed a crash when a fling is still scrolling after a split pane is closed.
- Fixed saved keyboard layout and font size being applied to the running terminal.
- Fixed search matches being stale after returning to the app.

### Extra keys and input

- Fixed an extra key press being dropped after a swipe to a popup key was cancelled.
- Fixed labels of active extra keys being hard to read while pressed, and a removed locked key
  staying applied.
- Fixed input tools problems found in review.
- Fixed a `PROMPT_COMMAND` in the bash startup files turning off startup automation.

### Sessions and background commands

- Fixed an older queued session save replacing the snapshot saved on Exit.
- Fixed a restored failsafe session running the startup commands.
- Fixed a session started from the profiles manager being skipped after the terminal was
  recreated.
- Fixed deleted saved history of sessions still being viewable and saveable again.
- Fixed background commands hanging forever when a child keeps the output open.

### Backup, restore and file operations

- Fixed backup and restore crashing on devices without a document picker.
- Fixed backup leaving out every folder named `cache` or `tmp`, anywhere in the tree.
- Fixed failed or cancelled backups leaving a truncated archive under the normal name.
- Fixed restore stopping halfway when an archive entry conflicts with the disk.
- Fixed the file manager copy and editor save leaking file descriptors.
- Fixed a crash when a file operation finishes after the file manager is closed.
- Fixed file-system failures now being wrapped as IO exceptions.

### Git and SSH

- Fixed a clone URL starting with `-` being taken as a git option.
- Fixed a large git diff freezing the app while it was laid out.
- Fixed git status losing non-ASCII file names and hiding merge conflicts.
- Fixed Git and SSH results crashing the app after the activity was recreated.
- Fixed renaming an SSH connection keeping the old one as well.
- Fixed the SSH manager being able to destroy or break `~/.ssh/config`.
- Fixed *Copy key to server* failing for connections with an identity file or jump host.

### Package management and repositories

- Fixed official packages installed through apt's recursive mode skipping the compatibility
  rewrite.
- Fixed the official packages layer keeping the wrapper and keys of the app version that
  enabled it.
- Fixed repository switch and Remove acting on another repository after the file changed.

### Updates

- Fixed an update without a published checksum being installed without asking.
- Fixed *Update now* opening a screen that said the app is up to date.

### Settings and theming

- Fixed settings search showing empty categories and hiding installed plugins.
- Fixed the keyboard editor claiming a backup was saved when there was no file.
- Fixed Theme Studio problems found in review, including a lint error when the background image
  is removed.
- Fixed the system monitor freezing while it measured the storage.

### Build and lint

- Fixed crashes on Android 7 found by lint, and lint errors.
- Changed the libraries of Android lint to be constrained to versions with security fixes.
- Removed strings and a layout that are no longer used.
- Rewrapped the description of session persistence.

### Tests

- Added a test for searching the settings.
- Added tests for history bytes, the default keyboard layout and bounded output waits.

## 1.1.2 and earlier

See the [GitHub releases](https://github.com/GHostDood141/termux-app-RE/releases) for the
versions before this changelog was introduced.
