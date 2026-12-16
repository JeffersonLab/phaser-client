#!/bin/bash

#
# phaser-client requires Java 11
# If run on RHEL7, you may default to Java 8, and fail to launch
# Therefore, this script checks if you are on RHEL9 (good), else ssh to RHEL9
#

RHEL9=opsl90
client=/cs/certified/apps/phaser/PRO/bin/phaser-client
if [[ "$HOST_ARCH" == "rhel-9-x86_64" ]]; then
  exec "$client" "$@"
fi

# SSH sends a single command string to the remote shell. Quote each argument there too.
command="$client"
for arg in "$@"; do
  printf -v quoted '%q' "$arg"
  command+=" $quoted"
done
exec ssh -q "$RHEL9" "$command"
