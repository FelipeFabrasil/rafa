import { useEffect } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { historyIndex, isLoginPath, locationPath, previousAppPath, recordAppHistory } from "./navigation";

export function useAppHistory() {
  const location = useLocation();

  useEffect(() => {
    recordAppHistory(locationPath(location.pathname, location.search), historyIndex());
  }, [location.pathname, location.search, location.key]);
}

export default function BackButton() {
  const location = useLocation();
  const navigate = useNavigate();

  function goBack() {
    const currentPath = locationPath(location.pathname, location.search);
    const previous = previousAppPath(currentPath, historyIndex());
    if (previous && previous.steps > 0 && !isLoginPath(previous.path)) {
      navigate(-previous.steps);
      return;
    }
    if (currentPath !== "/") {
      navigate("/");
    }
  }

  return (
    <div className="page-back">
      <button className="btn-ghost" type="button" onClick={goBack}>
        Voltar
      </button>
    </div>
  );
}
