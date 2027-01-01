Frozen copies of the upstream NuvioMedia/NuvioTV pull requests that the release build applies.
The build never downloads them again. To add or update one, save `git format-patch --stdout` of its commits
as `<number>.patch` here, read the diff, then add the number to `PRS` in `.github/workflows/build-apk.yml`.
