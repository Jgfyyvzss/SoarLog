# R8 rules for the release build.
#
# Room, kotlinx.serialization, OkHttp, WorkManager and Navigation ship their own rules inside their libraries, and
# the app's JSON code names every serializer explicitly, so nothing needs keeping by hand yet. Add a rule here only
# for a crash that a release build shows and a debug build does not, with a comment saying which.
