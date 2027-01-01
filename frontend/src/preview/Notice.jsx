import styles from './Notice.module.css';

/** Above every page of the preview */
export default function Notice() {
    return (
        <p className={`shuts ${styles.notice}`}>
            <span><strong>Preview.</strong> Sample data, nothing is saved.</span>
            <a href="https://github.com/AlbertCySe/SHUTS">GitHub</a>
        </p>
    );
}
