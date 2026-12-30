
import { registerPlugin } from "@capacitor/core";

const FolderAccess = registerPlugin("FolderAccess");

const CATALOG_URL =
  "https://raw.githubusercontent.com/hitmanrepo/open-exercise-illustrations/main/exercises.json";

const IMAGE_BASE =
  "https://raw.githubusercontent.com/hitmanrepo/open-exercise-illustrations/main/";

export async function loadExerciseImages() {
  const response = await fetch(CATALOG_URL);

  if (!response.ok) {
    throw new Error("Could not load the exercise catalog.");
  }

  const catalog = await response.json();

  const paths = [
    ...new Set(
      catalog.exercises.flatMap((exercise) =>
        Object.values(exercise.images || {}).filter(
          (path) => typeof path === "string" && path.length > 0
        )
      )
    )
  ];

  if (paths.length !== 796) {
    throw new Error(
      `Expected 796 images, but found ${paths.length}. Download stopped to prevent an incomplete library.`
    );
  }

  return paths;
}

export async function chooseDownloadsFolder() {
  const result = await FolderAccess.chooseFolder();
  return result.folderUri;
}

export async function downloadExerciseImage(folderUri, imagePath) {
  const cleanPath = imagePath.replace(/^\/+/, "").replace(/^images\//, "");

  const result = await FolderAccess.downloadImage({
    folderUri,
    relativePath: cleanPath,
    url: IMAGE_BASE + imagePath.replace(/^\/+/, "")
  });

  return result;
}
